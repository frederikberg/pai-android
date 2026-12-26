package com.frederikberg.pai.dictation

import android.content.Context
import android.media.AudioDeviceInfo
import android.os.SystemClock
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.audio.AudioSession
import com.frederikberg.pai.composer.draftLines
import com.frederikberg.pai.contract.VoiceSttMode
import com.frederikberg.pai.kit.api.getVoiceTicket
import com.frederikberg.pai.kit.api.transcribeTakePiece
import com.frederikberg.pai.kit.dictation.Dictation
import com.frederikberg.pai.kit.dictation.DictationHost
import com.frederikberg.pai.kit.dictation.DictationNote
import com.frederikberg.pai.kit.dictation.DictationServer
import com.frederikberg.pai.kit.dictation.DirectoryRecordings
import com.frederikberg.pai.kit.dictation.InMemoryRecordings
import com.frederikberg.pai.kit.dictation.OkHttpVoiceSocketOpener
import com.frederikberg.pai.kit.dictation.RecordingLibrary
import com.frederikberg.pai.kit.dictation.SilenceGateSettings
import com.frederikberg.pai.kit.dictation.TakeMode
import com.frederikberg.pai.kit.dictation.UplinkDependencies
import com.frederikberg.pai.kit.dictation.VoiceDevice
import com.frederikberg.pai.kit.fixtures.FixtureVoiceSocketOpener
import com.frederikberg.pai.kit.live.Reachability
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.platform.DeviceNames
import com.frederikberg.pai.playback.audioSession
import com.frederikberg.pai.settings.phoneMicrophone
import com.frederikberg.pai.settings.settingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import timber.log.Timber
import java.io.File

/** Dictation for [connection]'s sign-in: one take at a time for the whole app, ended with the sign-in. */
@OptIn(ExperimentalCoroutinesApi::class)
fun AppGraph.dictation(connection: Connection): Dictation =
    connectionStores.get(connection, Dictation::class) { storeScope ->
        // Every rule of a take runs on one thread; the recording's writes are small and sequential.
        val scope = CoroutineScope(storeScope.coroutineContext + Dispatchers.IO.limitedParallelism(1))
        val phone = phoneMicrophone()
        val host = AndroidDictationHost(appContext, audioSession(connection), phone::preferred)
        val transcribe: suspend (String, ByteArray, String?) -> String = { takeId, wav, previous ->
            connection.api.transcribeTakePiece(takeId, wav, previous)
        }
        val deviceName = DeviceNames.of(appContext)
        val opener =
            if (fixtureMode) {
                FixtureVoiceSocketOpener(scope)
            } else {
                OkHttpVoiceSocketOpener(httpClient, OkHttpVoiceSocketOpener.socketUrl(connection.serverUrl))
            }
        val dictation =
            Dictation(
                scope = scope,
                server =
                    DictationServer(
                        UplinkDependencies(
                            opener = opener,
                            ticket = { connection.api.getVoiceTicket() },
                            device = { VoiceDevice(deviceName, null) },
                            now = SystemClock::elapsedRealtime,
                            log = { Timber.i(it) },
                        ),
                        transcribe = transcribe,
                    ),
                drafts = draftLines(connection),
                host = host,
                recordings =
                    RecordingLibrary(
                        scope = storeScope,
                        disk = filesStore(connection, "recordings"),
                        // Beside the unsent work, so whatever removes a person's text from the phone removes their voice.
                        files =
                            if (fixtureMode) {
                                InMemoryRecordings()
                            } else {
                                DirectoryRecordings(File(appContext.filesDir, "stores/recordings-audio"))
                            },
                        transcribe = transcribe,
                    ),
                notify = { note -> notices.show(textOf(appContext, note)) },
                online = connection.reachability.map { it == Reachability.Online },
                silenceGate = { SilenceGateSettings(enabled = phone.ignoreSilence) },
            )
        host.onCaptureFailed = dictation::captureFailed
        scope.launch {
            try {
                awaitCancellation()
            } finally {
                // A sign-out ends a running take where it stands.
                withContext(NonCancellable) { host.release() }
            }
        }
        dictation
    }

/** The recordings kept on this phone. */
fun AppGraph.recordings(connection: Connection): RecordingLibrary = dictation(connection).recordings

/** When the person wants their words made out, unless they choose otherwise for one take. */
fun AppGraph.takeMode(connection: Connection): TakeMode {
    val chosen = settingsStore(connection).state.value.person["recording_mode"] as? JsonPrimitive
    return if (chosen?.contentOrNull == VoiceSttMode.Batch.raw) TakeMode.Batch else TakeMode.Live
}

/** [note] in words. */
fun textOf(
    context: Context,
    note: DictationNote,
): String =
    when (note) {
        DictationNote.MicrophoneFailed -> context.getString(R.string.sessiontools_dictation_mic_failed)
        DictationNote.PartLost -> context.getString(R.string.sessiontools_dictation_part_lost)
        DictationNote.NoConnection -> context.getString(R.string.sessiontools_recording_offline_kept)
        is DictationNote.Server -> note.text
    }

/** The microphone, the foreground service and the take's recording on this phone. */
private class AndroidDictationHost(
    private val context: Context,
    private val audio: AudioSession,
    preferred: () -> AudioDeviceInfo?,
) : DictationHost {
    private val microphone = MicrophoneCapture(context, preferred)
    private var hold: AutoCloseable? = null
    var onCaptureFailed: () -> Unit = {}

    override fun startCapture(onChunk: (ShortArray) -> Unit): Boolean {
        // A reply being read aloud pauses first: the speaker's voice would reach the microphone.
        val held = audio.beginCapture()
        if (!microphone.start(onChunk) { onCaptureFailed() }) {
            held.close()
            return false
        }
        hold = held
        return true
    }

    override fun stopCapture() {
        microphone.stop()
        hold?.close()
        hold = null
    }

    override fun enterForeground(draftKey: String) = DictationService.start(context)

    override fun leaveForeground() = DictationService.stop(context)

    fun release() {
        stopCapture()
        leaveForeground()
    }
}
