package com.frederikberg.pai.playback

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.audio.AudioSession
import com.frederikberg.pai.kit.playback.ApiPlaybackSource
import com.frederikberg.pai.kit.playback.ApiVoicesRemote
import com.frederikberg.pai.kit.playback.PlaybackEngine
import com.frederikberg.pai.kit.playback.PlaybackStore
import com.frederikberg.pai.kit.playback.PlaybackVoicesStore
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.transcript.transcripts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The phone's audio for [connection]'s sign-in: one place every player and every microphone use asks first. */
fun AppGraph.audioSession(connection: Connection): AudioSession =
    connectionStores.get(connection, AudioSession::class) { AudioSession(appContext) }

/** Whether [sessionId]'s replies are read aloud: the persisted switch, so a send is told without building the player. */
fun AppGraph.playbackIsOn(sessionId: String): Boolean =
    sessionId in PlaybackPreferencesMemory(prefs(PLAYBACK_PREFS)).modes

/** The player of [connection]'s sign-in, built on first use and let go of at sign-out. */
fun AppGraph.playback(connection: Connection): PlaybackController =
    connectionStores.get(connection, PlaybackController::class) { storeScope ->
        // The player and its callbacks live on the main thread; the scope still ends with the sign-in.
        val scope = CoroutineScope(storeScope.coroutineContext + Dispatchers.Main.immediate)
        val audio = audioSession(connection)
        val output = ReplyAudioOutput(audio)
        val store = PlaybackStore(PlaybackPreferencesMemory(prefs(PLAYBACK_PREFS)))
        val directory = sessionDirectory(connection)
        val engine =
            PlaybackEngine(
                store,
                ApiPlaybackSource(connection.api),
                output,
                scope,
                notify = { message, _ -> notices.show(message) },
            )
        val voices = PlaybackVoicesStore(scope, ApiVoicesRemote(connection.api), VoiceSampleSpeaker(audio))
        PlaybackController(
            context = appContext,
            scope = scope,
            store = store,
            engine = engine,
            voices = voices,
            transcripts = transcripts(connection),
            notices = notices,
            titleOf = { id ->
                directory
                    .session(id)
                    .value
                    ?.title
                    ?.takeIf { it.isNotBlank() }
            },
            audio = audio,
            output = output,
            inFront = lifecycle.inFront,
            keepStreams = connection.streams::keepSessionsOpen,
        ).also { controller ->
            scope.launch {
                try {
                    awaitCancellation()
                } finally {
                    withContext(NonCancellable + Dispatchers.Main) { controller.release() }
                }
            }
        }
    }

private const val PLAYBACK_PREFS = "playback"
