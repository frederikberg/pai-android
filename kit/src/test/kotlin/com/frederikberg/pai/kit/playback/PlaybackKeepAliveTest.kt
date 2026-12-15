package com.frederikberg.pai.kit.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackKeepAliveTest {
    private fun inputs(
        outOfSight: Boolean = true,
        autoplayOn: Boolean = true,
        player: PlaybackStatus? = null,
        working: Boolean = false,
        watching: Boolean = false,
        voiceBusy: Boolean = false,
    ) = PlaybackKeepAlive.Inputs(outOfSight, autoplayOn, player, working, watching || working, voiceBusy)

    private fun seconds(n: Long) = n * 1_000

    private fun PlaybackKeepAlive.at(
        second: Long,
        inputs: PlaybackKeepAlive.Inputs,
    ) = update(inputs, seconds(second))

    @Test
    fun theGapAfterAReplyIsHeldSoTheNextOneStillArrives() {
        val keepAlive = PlaybackKeepAlive()
        assertTrue(keepAlive.at(0, inputs(player = PlaybackStatus.Playing, working = true)))
        assertTrue(keepAlive.at(30, inputs(working = true)))
        assertTrue(keepAlive.at(35, inputs(working = false)))
        assertTrue(keepAlive.at(40, inputs(player = PlaybackStatus.Loading, working = true)))
    }

    @Test
    fun nothingIsHeldInFrontOfThePerson() {
        assertFalse(
            PlaybackKeepAlive().at(0, inputs(outOfSight = false, player = PlaybackStatus.Playing, working = true)),
        )
    }

    @Test
    fun autoplayOffLetsTheAppGo() {
        val keepAlive = PlaybackKeepAlive()
        assertFalse(keepAlive.at(0, inputs(autoplayOn = false, player = PlaybackStatus.Playing, working = true)))
        assertTrue(keepAlive.at(1, inputs(player = PlaybackStatus.Playing)))
        assertFalse(keepAlive.at(2, inputs(autoplayOn = false)))
    }

    @Test
    fun letsGoOnceTheSessionsStopWorking() {
        val keepAlive = PlaybackKeepAlive()
        keepAlive.at(0, inputs(player = PlaybackStatus.Playing))
        assertTrue(keepAlive.update(inputs(), PlaybackKeepAlive.QUIET_GRACE_MS))
        assertFalse(keepAlive.update(inputs(), PlaybackKeepAlive.QUIET_GRACE_MS + 1_000))
    }

    @Test
    fun aWorkingSessionExtendsTheWaitUpToTheCap() {
        val keepAlive = PlaybackKeepAlive()
        keepAlive.at(0, inputs(player = PlaybackStatus.Playing))
        var now = 60_000L
        while (now <= PlaybackKeepAlive.MAX_WAIT_MS) {
            assertTrue("at $now", keepAlive.update(inputs(working = true), now))
            now += 60_000
        }
        assertFalse(keepAlive.update(inputs(working = true), now))
    }

    @Test
    fun leavingOnAWatchedSessionHoldsTheGraceButNeverLongerThanItsSilence() {
        val keepAlive = PlaybackKeepAlive()
        // Send, then lock at once: the turn is not reported yet, but the session is being watched.
        assertTrue(keepAlive.at(0, inputs(watching = true)))
        assertTrue(keepAlive.update(inputs(watching = true), PlaybackKeepAlive.QUIET_GRACE_MS))
        assertFalse(keepAlive.update(inputs(watching = true), PlaybackKeepAlive.QUIET_GRACE_MS + 1_000))
    }

    @Test
    fun leavingWithNothingComingHoldsNothingAndLaterWorkCannotStartIt() {
        val keepAlive = PlaybackKeepAlive()
        assertFalse(keepAlive.at(0, inputs()))
        // Out of sight and idle already: a foreground service can no longer be started for work that shows up now.
        assertFalse(keepAlive.at(5, inputs(working = true)))
    }

    @Test
    fun aPausedOrFailedReplyIsNotWaitedBehindAndPlayingAgainResumesTheWait() {
        val keepAlive = PlaybackKeepAlive()
        keepAlive.at(0, inputs(player = PlaybackStatus.Playing, working = true))
        assertFalse(keepAlive.at(5, inputs(player = PlaybackStatus.Paused, working = true)))
        assertFalse(keepAlive.at(6, inputs(player = PlaybackStatus.Error, working = true)))
        assertTrue(keepAlive.at(10, inputs(player = PlaybackStatus.Playing, working = true)))
        assertTrue(keepAlive.at(20, inputs(working = true)))
    }

    @Test
    fun aReleasedWaitStaysEndedUntilTheAppIsInFrontAgain() {
        val keepAlive = PlaybackKeepAlive()
        keepAlive.at(0, inputs(working = true))
        keepAlive.release()
        assertFalse(keepAlive.holding)
        assertFalse(keepAlive.at(5, inputs(working = true)))
        keepAlive.at(10, inputs(outOfSight = false))
        assertTrue(keepAlive.at(20, inputs(working = true)))
    }

    @Test
    fun aDictationHoldsNothingForAReply() {
        assertFalse(
            PlaybackKeepAlive().at(0, inputs(player = PlaybackStatus.Playing, working = true, voiceBusy = true)),
        )
    }

    @Test
    fun onlyAConnectedAutoplaySessionCountsAsWorkingOrWatched() {
        val modes = mapOf("a" to SessionPlayback(autoplay = true), "b" to SessionPlayback(autoplay = false))

        fun working(
            processing: Set<String>,
            streaming: Set<String>,
        ) = PlaybackKeepAlive.autoplayWorking(modes, { it in processing }, { it in streaming })

        assertTrue(working(setOf("a"), setOf("a")))
        assertFalse(working(setOf("a"), emptySet()))
        assertFalse(working(setOf("b"), setOf("b")))
        assertFalse(working(setOf("c"), setOf("c")))
        assertTrue(PlaybackKeepAlive.autoplayWatching(modes) { it == "a" })
        assertFalse(PlaybackKeepAlive.autoplayWatching(modes) { it == "b" })
    }
}
