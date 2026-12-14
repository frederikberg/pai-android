package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.contract.PlaybackManifest
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * What plays through the output: a reply is a run of segment files fetched one by one (the next one ahead
 * of need) and handed to the output in turn. State for the screens goes to [PlaybackStore]; this class
 * holds the segments and the intent. It runs on one thread, the one [scope] dispatches to.
 */
class PlaybackEngine(
    private val store: PlaybackStore,
    private val source: PlaybackSource,
    private val output: PlaybackOutput,
    private val scope: CoroutineScope,
    /** Words for the person outside the player's own line; [warning] marks a failure. */
    private val notify: (message: String, warning: Boolean) -> Unit,
    private val tickMs: Long = TICK_MS,
) {
    /** The reply the engine holds: its manifest and every segment fetched so far. */
    private class Track(
        val sessionId: String,
        val messageId: Long,
        val manifest: PlaybackManifest,
    ) {
        var index = 0
        val segments = HashMap<Int, ByteArray>()
        val inflight = HashMap<Int, Deferred<ByteArray>>()
        val failed = HashSet<Int>()

        /** Parts their voice refused on their own text; asking again would fail the same way. */
        val unreadable = HashSet<Int>()
        var skipNoted = false
        val measured = HashMap<Int, Int>()
    }

    /** Fetches, the ticker and the output's callbacks run here: one failing never takes the others, or the caller's scope, with it. */
    private val work = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))

    private var track: Track? = null

    /** The reply a failed start was for, so Play can try it again. */
    private var retry: QueuedReply? = null

    /** Whether the loaded segment is the one the track points at. */
    private var loaded = false
    private var intentToPlay = false

    /** Bumped by every start, seek and stop; an answer that finds it moved is stale and dropped. */
    private var epoch = 0
    private var ticker: Job? = null

    init {
        output.onFinished = { work.launch { segmentEnded() } }
        output.onInterrupted = ::interrupted
    }

    /**
     * Starts a reply from its beginning. [user] is a tap: it empties the queue and says out loud when a
     * reply has nothing to read. Without it this is an autoplay or a queue step, which stays quiet about a
     * reply that turns out to be all code.
     */
    suspend fun start(
        sessionId: String,
        messageId: Long,
        title: String,
        user: Boolean = false,
    ) {
        if (user) store.setQueue(emptyList())
        val mine = ++epoch
        releaseTrack()
        retry = QueuedReply(sessionId, messageId, title)
        intentToPlay = true
        store.setCurrent(PlaybackCurrent(sessionId, messageId, title))
        val manifest =
            try {
                source.manifest(sessionId, messageId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mine != epoch) return
                if ((e as? PlaybackRefusal)?.isNothingToRead == true) {
                    if (user) notify(NOTHING_TO_READ, false)
                    retry = null
                    store.setCurrent(null)
                    startNext()
                } else {
                    fail(e)
                }
                return
            }
        if (mine != epoch) return
        val fresh = Track(sessionId, messageId, manifest)
        track = fresh
        store.patchCurrent { it.copy(usage = manifest.usage, durationMs = totalMs()) }
        playSegment(0, 0, mine)
    }

    /** An autoplay arrival: plays now when idle, else waits its turn behind what is playing. */
    suspend fun enqueue(reply: QueuedReply) {
        val state = store.state.value
        if (state.current?.messageId == reply.messageId || state.queue.any { it.messageId == reply.messageId }) return
        if (state.current == null) {
            start(reply.sessionId, reply.messageId, reply.title)
        } else {
            store.setQueue(state.queue + reply)
        }
    }

    suspend fun play() {
        val current = store.state.value.current ?: return
        val held = track
        if (held == null) {
            retry
                ?.takeIf {
                    current.status == PlaybackStatus.Error
                }?.let { start(it.sessionId, it.messageId, it.title, user = true) }
            return
        }
        intentToPlay = true
        if (current.status == PlaybackStatus.Error || !loaded) {
            playSegment(held.index, output.positionMs, ++epoch)
            return
        }
        store.patchCurrent { it.copy(notice = null) }
        tryPlay(epoch)
    }

    fun pause() {
        intentToPlay = false
        output.pause()
        ticker?.cancel()
        store.patchCurrent { if (it.status == PlaybackStatus.Error) it else it.copy(status = PlaybackStatus.Paused) }
    }

    suspend fun toggle() {
        val status =
            store.state.value.current
                ?.status ?: return
        if (status == PlaybackStatus.Playing || (status == PlaybackStatus.Loading && intentToPlay)) pause() else play()
    }

    /** Moves within the whole reply, across segment boundaries. */
    suspend fun seekTo(positionMs: Int) {
        val held = track ?: return
        val durations = PlaybackModel.segmentDurationsMs(held.manifest, held.measured)
        val (index, offsetMs) = PlaybackModel.locate(durations, positionMs.coerceIn(0, durations.sum()))
        if (index == held.index && loaded) {
            output.seekTo(offsetMs)
            val position = PlaybackModel.positionOf(durations, index, offsetMs)
            store.patchCurrent { it.copy(positionMs = position) }
            return
        }
        playSegment(index, offsetMs, ++epoch)
    }

    suspend fun skip(deltaMs: Int) {
        val current = store.state.value.current ?: return
        seekTo(current.positionMs + deltaMs)
    }

    /** Lets go of the reply and the queue behind it. */
    fun stop() {
        epoch++
        retry = null
        intentToPlay = false
        releaseTrack()
        store.setCurrent(null)
        store.setQueue(emptyList())
    }

    fun setSpeed(speed: Double) {
        store.setSpeed(speed)
        output.setRate(speed)
    }

    private fun totalMs(): Int =
        track?.let { PlaybackModel.segmentDurationsMs(it.manifest, it.measured).sum() } ?: 0

    private suspend fun playSegment(
        index: Int,
        offsetMs: Int,
        mine: Int,
    ) {
        val held = track ?: return
        held.index = index
        loaded = false
        ticker?.cancel()
        store.patchCurrent { it.copy(status = PlaybackStatus.Loading, notice = null) }
        val audio =
            try {
                if (index in held.unreadable) throw PlaybackRefusal.unreadablePart
                loadSegment(held, index)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mine != epoch) return
                if ((e as? PlaybackRefusal)?.isPartFailure == true) skipPart(held, index, mine) else fail(e)
                return
            }
        if (mine != epoch || track !== held) return
        val measuredMs =
            try {
                output.load(audio, offsetMs, store.state.value.speed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (mine == epoch) fail(e)
                return
            }
        if (mine != epoch || track !== held) return
        if (measuredMs > 0) held.measured[index] = measuredMs
        loaded = true
        val durations = PlaybackModel.segmentDurationsMs(held.manifest, held.measured)
        val position = PlaybackModel.positionOf(durations, index, offsetMs)
        store.patchCurrent { it.copy(positionMs = position, durationMs = durations.sum()) }
        if (intentToPlay) tryPlay(mine) else store.patchCurrent { it.copy(status = PlaybackStatus.Paused) }
    }

    private fun tryPlay(mine: Int) {
        try {
            output.play()
        } catch (e: PlaybackOutputException) {
            if (mine == epoch) fail(e)
            return
        }
        if (mine != epoch) return
        store.patchCurrent { it.copy(status = PlaybackStatus.Playing, notice = null) }
        ticker?.cancel()
        ticker =
            work.launch {
                while (true) {
                    delay(tickMs)
                    tick()
                }
            }
    }

    private suspend fun loadSegment(
        held: Track,
        index: Int,
    ): ByteArray {
        held.segments[index]?.let { return it }
        val pending =
            held.inflight.getOrPut(index) {
                held.failed.remove(index)
                work.async { source.segment(held.sessionId, held.messageId, index) }
            }
        try {
            val audio = pending.await()
            if (track === held) held.segments[index] = audio
            held.inflight.remove(index)
            return audio
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            held.failed += index
            if ((e as? PlaybackRefusal)?.isPartFailure == true) held.unreadable += index
            held.inflight.remove(index)
            throw e
        }
    }

    /** Leaves out a part its voice could not read, says so once per reply, and plays on. */
    private suspend fun skipPart(
        held: Track,
        index: Int,
        mine: Int,
    ) {
        if (track !== held) return
        if (!held.skipNoted) {
            held.skipNoted = true
            notify(SKIPPED_PART, false)
        }
        if (index + 1 < held.manifest.segments.size) playSegment(index + 1, 0, mine) else finishReply(held)
    }

    private fun fail(error: Exception) {
        intentToPlay = false
        ticker?.cancel()
        val message =
            when {
                error is PlaybackRefusal -> error.message
                error is ApiError -> error.userMessage
                else -> error.message?.takeIf { it.isNotBlank() } ?: "Playback failed."
            }
        output.pause()
        store.patchCurrent { it.copy(status = PlaybackStatus.Error, notice = message) }
        notify(message, true)
    }

    private fun releaseTrack() {
        ticker?.cancel()
        track?.inflight?.values?.forEach { it.cancel() }
        track = null
        loaded = false
        output.clear()
    }

    private suspend fun startNext() {
        val next =
            store.state.value.queue
                .firstOrNull() ?: return
        store.setQueue(
            store.state.value.queue
                .drop(1),
        )
        start(next.sessionId, next.messageId, next.title)
    }

    private fun tick() {
        val held = track ?: return
        if (!loaded) return
        val durations = PlaybackModel.segmentDurationsMs(held.manifest, held.measured)
        val at = output.positionMs
        val position = PlaybackModel.positionOf(durations, held.index, at)
        store.patchCurrent { it.copy(positionMs = position) }
        val next = held.index + 1
        if (next < durations.size &&
            durations[held.index] - at < PlaybackModel.PREFETCH_AHEAD_MS &&
            next !in held.segments &&
            next !in held.inflight &&
            next !in held.failed
        ) {
            work.launch { runCatching { loadSegment(held, next) } }
        }
    }

    private suspend fun segmentEnded() {
        val held = track ?: return
        if (!loaded) return
        val next = held.index + 1
        if (next < held.manifest.segments.size) {
            playSegment(next, 0, epoch)
        } else {
            finishReply(held)
        }
    }

    private suspend fun finishReply(held: Track) {
        store.markHeard(held.messageId)
        retry = null
        releaseTrack()
        store.setCurrent(null)
        startNext()
    }

    private fun interrupted() {
        if (track == null || !loaded) return
        intentToPlay = false
        ticker?.cancel()
        store.patchCurrent { it.copy(status = PlaybackStatus.Paused) }
    }

    companion object {
        const val TICK_MS = 500L
        const val NOTHING_TO_READ = "There is nothing to read aloud in this reply."
        const val SKIPPED_PART = "A part of this reply could not be read aloud and was skipped."
    }
}
