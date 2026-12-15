package com.frederikberg.pai.kit.playback

/**
 * Whether autoplay keeps the app running while it is out of sight, so the next reply can start.
 *
 * A backgrounded app is cut off from the network soon after it stops being foreground, and an app that
 * is not running cannot start a foreground service or a player either. So while autoplay is on and an
 * autoplay session may still answer, the app holds on to a foreground service and to those sessions'
 * streams through the gap after a reply, and lets go once nothing is coming. This decides when; the app
 * supplies the service and the streams.
 *
 * Holding begins only where the app still has the right to start a foreground service: while a reply
 * plays, or at the moment the app leaves the screen. A wait the person or the system ended stays ended
 * until a reply plays again or the app is back in front.
 */
class PlaybackKeepAlive {
    /** What the app shows now. */
    data class Inputs(
        /** The app is not in front of the person (locked, another app, the home screen). */
        val outOfSight: Boolean,
        /** Some session has playback with autoplay on. */
        val autoplayOn: Boolean,
        /** The player's state; null when it holds no reply. */
        val player: PlaybackStatus?,
        /** A session with autoplay on is mid-turn on a connected stream, so a reply may yet arrive. */
        val autoplayWorking: Boolean,
        /** A session with autoplay on has a connected stream: a message just sent there may not show as a turn yet. */
        val autoplayWatching: Boolean,
        /** A dictation holds the microphone; nothing is held for a reply then. */
        val voiceBusy: Boolean,
    )

    /** Whether the app is to stay running now. */
    var holding = false
        private set

    private var outOfSightAt: Long? = null
    private var lastReplyAt: Long? = null
    private var lastWorkAt: Long? = null

    /** The person or the system ended the wait; it stays ended until the app is in front again. */
    private var released = false

    /**
     * Recomputes [holding] from what the app shows now, at [nowMs]. Call it on every change of an input
     * and periodically while holding, so the grace runs out without anything else happening.
     */
    fun update(
        inputs: Inputs,
        nowMs: Long,
    ): Boolean {
        if (!inputs.outOfSight) {
            holding = false
            outOfSightAt = null
            lastReplyAt = null
            lastWorkAt = null
            released = false
            return holding
        }
        val leaving = outOfSightAt == null
        if (leaving) outOfSightAt = nowMs
        val replyInHand = inputs.player == PlaybackStatus.Playing || inputs.player == PlaybackStatus.Loading
        if (replyInHand) {
            lastReplyAt = nowMs
            // A reply playing again (Play from the lock screen) is audio already running; the wait after it is wanted again.
            released = false
        }
        // Leaving the screen on a watched autoplay session starts the grace: the person may have sent a
        // message and locked the phone before its turn was reported.
        if (replyInHand || inputs.autoplayWorking || (leaving && inputs.autoplayWatching)) lastWorkAt = nowMs
        holding = shouldHold(inputs, replyInHand, leaving, nowMs)
        return holding
    }

    private fun shouldHold(
        inputs: Inputs,
        replyInHand: Boolean,
        leaving: Boolean,
        nowMs: Long,
    ): Boolean {
        if (released || !inputs.autoplayOn || inputs.voiceBusy) return false
        // A reply the person paused, or one that failed, is theirs to resume; nothing to wait for.
        if (inputs.player == PlaybackStatus.Paused || inputs.player == PlaybackStatus.Error) return false
        if (replyInHand) return true
        if (!holding && !(leaving && (inputs.autoplayWorking || inputs.autoplayWatching))) return false
        val sinceWork = lastWorkAt?.let { nowMs - it } ?: Long.MAX_VALUE
        val sinceReply = nowMs - (lastReplyAt ?: outOfSightAt ?: nowMs)
        return sinceWork <= QUIET_GRACE_MS && sinceReply <= MAX_WAIT_MS
    }

    /** The person ended the wait, or the system would not let it run: stop holding until a reply plays again or the app is in front again. */
    fun release() {
        released = true
        holding = false
    }

    companion object {
        /** How long the gap after the last reply, or after the last sign that an autoplay session was still working, is held. */
        const val QUIET_GRACE_MS = 120_000L

        /** The longest the app is held with no reply playing, however long a session keeps working. */
        const val MAX_WAIT_MS = 30 * 60_000L

        /** Whether any session with autoplay on is working on a turn whose stream is connected. */
        fun autoplayWorking(
            modes: Map<String, SessionPlayback>,
            isProcessing: (String) -> Boolean,
            isStreaming: (String) -> Boolean,
        ): Boolean = modes.any { (id, mode) -> mode.autoplay && isProcessing(id) && isStreaming(id) }

        /** Whether any session with autoplay on has a connected stream, so an arrival would be heard. */
        fun autoplayWatching(
            modes: Map<String, SessionPlayback>,
            isStreaming: (String) -> Boolean,
        ): Boolean = modes.any { (id, mode) -> mode.autoplay && isStreaming(id) }
    }
}
