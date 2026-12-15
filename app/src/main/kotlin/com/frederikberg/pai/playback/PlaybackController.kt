package com.frederikberg.pai.playback

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.frederikberg.pai.R
import com.frederikberg.pai.audio.AudioSession
import com.frederikberg.pai.kit.playback.PlaybackEngine
import com.frederikberg.pai.kit.playback.PlaybackKeepAlive
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.playback.PlaybackReplies
import com.frederikberg.pai.kit.playback.PlaybackReplyWatcher
import com.frederikberg.pai.kit.playback.PlaybackState
import com.frederikberg.pai.kit.playback.PlaybackStatus
import com.frederikberg.pai.kit.playback.PlaybackStore
import com.frederikberg.pai.kit.playback.PlaybackVoicesStore
import com.frederikberg.pai.kit.playback.Reply
import com.frederikberg.pai.kit.playback.SessionPlayback
import com.frederikberg.pai.kit.playback.WatchedSession
import com.frederikberg.pai.kit.transcript.Transcripts
import com.frederikberg.pai.ui.Notices
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The app's one player for one sign-in: a reply keeps playing across screens, with the screen off and
 * from the system's media controls. What decides what plays is the engine in `:kit`; this class wires it
 * to the speaker, the system's media session, the person's speed, autoplay arrivals and whatever holds
 * the microphone. Every call comes from the main thread.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackController(
    private val context: Context,
    private val scope: CoroutineScope,
    val store: PlaybackStore,
    private val engine: PlaybackEngine,
    val voices: PlaybackVoicesStore,
    private val transcripts: Transcripts,
    private val notices: Notices,
    private val titleOf: (String) -> String?,
    private val audio: AudioSession,
    private val output: ReplyAudioOutput,
    /** Whether the app is on screen. */
    private val inFront: StateFlow<Boolean>,
    /** Names the sessions whose live stream the background must leave open. */
    private val keepStreams: (Set<String>) -> Unit,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val state: StateFlow<PlaybackState> get() = store.state

    /** The system's view of the player; the media session service puts a session around it. */
    val sessionPlayer: ReplySessionPlayer =
        ReplySessionPlayer(
            Looper.getMainLooper(),
            object : ReplySessionPlayer.Transport {
                override fun play() = resume()

                override fun pause() = this@PlaybackController.pause()

                override fun seekTo(positionMs: Int) = this@PlaybackController.seekTo(positionMs)

                override fun skip(deltaMs: Int) = this@PlaybackController.skip(deltaMs)

                override fun step(direction: Int) = stepReply(direction)
            },
        )

    private val replies = HashMap<String, StateFlow<List<Reply>>>()
    private var bound: ListenableFuture<MediaController>? = null

    // Declared before the init block: its coroutines start running on the main thread at once.
    private val keepAlive = PlaybackKeepAlive()
    private var keepAliveInputs: PlaybackKeepAlive.Inputs? = null
    private var autoplaySessions: Set<String> = emptySet()
    private var waiting = false

    init {
        voices.loadPreferences()
        scope.launch {
            voices.state
                .map { it.preferences?.speed }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { speed -> if (speed != store.state.value.speed) engine.setSpeed(speed) }
        }
        scope.launch { watchArrivals() }
        scope.launch { watchKeepAlive() }
        scope.launch {
            // The grace runs out with nothing else happening.
            while (true) {
                delay(KEEP_ALIVE_RECHECK_MS)
                if (keepAlive.holding) reevaluateKeepAlive()
            }
        }
        scope.launch {
            // A dictation or call that starts pauses a reply: the speaker's voice would reach the microphone.
            audio.captureHolds
                .map { it > 0 }
                .distinctUntilChanged()
                .collect { holding ->
                    if (holding &&
                        store.state.value.current
                            ?.status == PlaybackStatus.Playing
                    ) {
                        engine.pause()
                    }
                }
        }
        scope.launch {
            store.state.map { it.current != null }.distinctUntilChanged().collect { active ->
                if (active) bind() else unbind()
            }
        }
        scope.launch { store.state.collect { showToSystem(it) } }
    }

    /** The replies of [sessionId] that have something to read aloud, oldest first, as its open transcript shows them. */
    fun repliesIn(sessionId: String): StateFlow<List<Reply>> =
        replies.getOrPut(sessionId) {
            transcripts
                .store(sessionId)
                .state
                .map { PlaybackReplies.of(it.rows) }
                .distinctUntilChanged()
                .stateIn(scope, SharingStarted.Eagerly, emptyList())
        }

    // region What the buttons do

    /** A tap on a reply's Listen chip: start it, or pause or resume it when it is the one in hand. */
    fun playReply(
        sessionId: String,
        reply: Reply,
    ) {
        val state = store.state.value
        if (!state.isOn(sessionId)) {
            store.enable(sessionId)
            notices.show(
                context.getString(R.string.sessiontools_playback_started),
                context.getString(R.string.sessiontools_playback_turn_off),
            ) { setSessionPlayback(sessionId, false) }
        }
        val current = state.current
        if (current != null && current.messageId == reply.messageId && current.status != PlaybackStatus.Error) {
            scope.launch { engine.toggle() }
        } else {
            scope.launch { engine.start(sessionId, reply.messageId, reply.title, user = true) }
        }
    }

    /** Switches playback on or off for one session; off also ends the reply in hand when it is that session's. */
    fun setSessionPlayback(
        sessionId: String,
        on: Boolean,
    ) {
        if (on) {
            store.enable(sessionId)
            return
        }
        store.disable(sessionId)
        if (store.state.value.current
                ?.sessionId == sessionId
        ) {
            engine.stop()
        }
    }

    fun setAutoplay(
        sessionId: String,
        autoplay: Boolean,
    ) = store.setAutoplay(sessionId, autoplay)

    fun toggle() {
        scope.launch { engine.toggle() }
    }

    private fun resume() {
        scope.launch { engine.play() }
    }

    fun pause() = engine.pause()

    fun skip(deltaMs: Int) {
        scope.launch { engine.skip(deltaMs) }
    }

    fun seekTo(positionMs: Int) {
        scope.launch { engine.seekTo(positionMs) }
    }

    /** The reply before (-1) or after (+1) the one in hand in its session; nothing at an end. */
    fun stepReply(direction: Int) {
        val current = store.state.value.current ?: return
        val target = neighbour(current.sessionId, current.messageId, direction) ?: return
        scope.launch { engine.start(current.sessionId, target.messageId, target.title, user = true) }
    }

    /** The speed: heard at once, saved to the person's settings. */
    fun setSpeed(speed: Double) {
        engine.setSpeed(speed)
        voices.pickSpeed(speed)
    }

    /** What the session is called in the session list, for the player's header. */
    fun sessionTitle(sessionId: String): String? = titleOf(sessionId)

    fun openSheet() = store.setSheetOpen(true)

    fun closeSheet() = store.setSheetOpen(false)

    private fun neighbour(
        sessionId: String,
        messageId: Long,
        direction: Int,
    ): Reply? {
        val list = repliesIn(sessionId).value
        val at = list.indexOfFirst { it.messageId == messageId }
        return if (at < 0) null else list.getOrNull(at + direction)
    }

    // endregion

    // region Following the app

    /** Replies that arrive in a session with autoplay on, while its transcript is open, join the queue. */
    private suspend fun watchArrivals() {
        val watcher = PlaybackReplyWatcher()
        store.state
            .map { it.modes.keys }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    emptyFlow()
                } else {
                    combine(
                        ids.map { id ->
                            transcripts.store(id).state.map { id to WatchedSession.of(it) }
                        },
                    ) { it.toMap() }
                }
            }.collect { sessions ->
                watcher.arrivals(store.state.value.modes, sessions).forEach { reply ->
                    scope.launch { engine.enqueue(reply) }
                }
            }
    }

    private fun showToSystem(state: PlaybackState) {
        val current = state.current
        if (current == null) {
            sessionPlayer.show(null)
            return
        }
        sessionPlayer.show(
            ReplySessionPlayer.Shown(
                current = current,
                speed = state.speed,
                album = titleOf(current.sessionId),
                previousTitle = neighbour(current.sessionId, current.messageId, -1)?.title,
                nextTitle = neighbour(current.sessionId, current.messageId, 1)?.title,
            ),
        )
    }

    /** Connecting a controller binds the media session service, which is what puts the notification up and keeps the process alive. */
    private fun bind() {
        if (bound != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        bound = MediaController.Builder(context, token).buildAsync()
    }

    private fun unbind() {
        bound?.let { MediaController.releaseFuture(it) }
        bound = null
    }

    // endregion

    // region Out of sight between replies

    /** What the keep-alive rules see of one session with playback on. */
    private data class SessionFacts(
        val autoplay: Boolean,
        val streaming: Boolean,
        val processing: Boolean,
    )

    /** Follows everything the keep-alive decision reads and re-decides on each change. */
    private suspend fun watchKeepAlive() {
        val sessions =
            store.state
                .map { state -> state.modes.mapValues { it.value.autoplay } }
                .distinctUntilChanged()
                .flatMapLatest { modes ->
                    if (modes.isEmpty()) {
                        flowOf(emptyMap())
                    } else {
                        combine(
                            modes.map { (id, autoplay) ->
                                transcripts.store(id).state.map { transcript ->
                                    id to SessionFacts(autoplay, transcript.streaming, transcript.processing)
                                }
                            },
                        ) { it.toMap() }
                    }
                }.distinctUntilChanged()
        combine(
            sessions,
            store.state.map { it.current?.status }.distinctUntilChanged(),
            inFront,
            audio.captureHolds.map { it > 0 }.distinctUntilChanged(),
        ) { facts, player, front, capturing ->
            autoplaySessions = facts.filterValues { it.autoplay }.keys
            val modes = facts.mapValues { SessionPlayback(it.value.autoplay) }
            PlaybackKeepAlive.Inputs(
                outOfSight = !front,
                autoplayOn = autoplaySessions.isNotEmpty(),
                player = player,
                autoplayWorking =
                    PlaybackKeepAlive.autoplayWorking(
                        modes,
                        isProcessing = { facts[it]?.processing == true },
                        isStreaming = { facts[it]?.streaming == true },
                    ),
                autoplayWatching =
                    PlaybackKeepAlive.autoplayWatching(modes, isStreaming = { facts[it]?.streaming == true }),
                voiceBusy = capturing,
            )
        }.collect {
            keepAliveInputs = it
            reevaluateKeepAlive()
        }
    }

    private fun reevaluateKeepAlive() {
        val inputs = keepAliveInputs ?: return
        keepAlive.update(inputs, clock())
        if (keepAlive.holding) {
            if (!waiting) {
                waiting = PlaybackWaitService.start(context)
                if (!waiting) keepAlive.release()
            }
        } else if (waiting) {
            waiting = false
            PlaybackWaitService.stop(context)
        }
        keepStreams(if (keepAlive.holding) autoplaySessions else emptySet())
    }

    /** The person ended the wait from its notification: nothing is held until a reply plays again or the app is in front. */
    fun endWait() {
        keepAlive.release()
        reevaluateKeepAlive()
    }

    // endregion

    /** Lets go of everything when the person signs out. */
    fun release() {
        engine.stop()
        if (waiting) PlaybackWaitService.stop(context)
        waiting = false
        unbind()
        sessionPlayer.show(null)
        output.release()
    }

    companion object {
        /** The step of the skip buttons, the lock screen's and the headset's. */
        const val SKIP_MS = PlaybackModel.SKIP_MS

        private const val KEEP_ALIVE_RECHECK_MS = 15_000L
    }
}
