package com.frederikberg.pai.dictation

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.frederikberg.pai.kit.dictation.VoiceFrames
import timber.log.Timber

/**
 * The microphone at the socket's own rate, so nothing is resampled here: the platform converts, with its
 * own filters. The voice-recognition source is the one tuned for a transcriber, without the echo
 * cancellation and noise suppression a call gets. Reads run on a thread of their own and hand over 100 ms
 * at a time.
 */
class MicrophoneCapture(
    private val context: Context,
    private val preferred: () -> AudioDeviceInfo? = { null },
) {
    private var record: AudioRecord? = null
    private var reader: Thread? = null

    @Volatile private var running = false

    val hasPermission: Boolean
        get() =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED

    /** False when the microphone cannot be opened; [onFailure] runs when it stops delivering later. */
    fun start(
        onChunk: (ShortArray) -> Unit,
        onFailure: () -> Unit,
    ): Boolean {
        if (running || !hasPermission) return false
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) return false
        val opened =
            try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minimum, CHUNK * 2 * 4),
                )
            } catch (e: SecurityException) {
                Timber.w(e, "microphone refused")
                return false
            } catch (e: IllegalArgumentException) {
                Timber.w(e, "microphone refused its format")
                return false
            }
        if (opened.state != AudioRecord.STATE_INITIALIZED) {
            opened.release()
            return false
        }
        preferred()?.let(opened::setPreferredDevice)
        opened.startRecording()
        if (opened.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            opened.release()
            return false
        }
        record = opened
        running = true
        reader =
            Thread({
                val buffer = ShortArray(CHUNK)
                while (running) {
                    val read = opened.read(buffer, 0, buffer.size)
                    when {
                        read > 0 -> onChunk(buffer.copyOf(read))
                        read < 0 -> {
                            Timber.w("microphone read failed: %d", read)
                            if (running) onFailure()
                            return@Thread
                        }
                    }
                }
            }, "dictation-microphone").also { it.start() }
        return true
    }

    /** No chunk arrives after this returns. */
    fun stop() {
        if (!running && record == null) return
        running = false
        record?.let { runCatching { it.stop() } }
        reader?.join(JOIN_MS)
        reader = null
        record?.release()
        record = null
    }

    private companion object {
        const val RATE = VoiceFrames.UPLINK_HZ

        /** 100 ms: the size the server and the silence gate are tuned for. */
        const val CHUNK = RATE / 10
        const val JOIN_MS = 1_000L
    }
}
