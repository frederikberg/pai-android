package com.frederikberg.pai.playback

import android.os.Looper
import androidx.media3.common.Player
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReplySessionPlayerTest {
    private val calls = mutableListOf<String>()

    private val player =
        ReplySessionPlayer(
            Looper.getMainLooper(),
            object : ReplySessionPlayer.Transport {
                override fun play() {
                    calls += "play"
                }

                override fun pause() {
                    calls += "pause"
                }

                override fun seekTo(positionMs: Int) {
                    calls += "seek $positionMs"
                }

                override fun skip(deltaMs: Int) {
                    calls += "skip $deltaMs"
                }

                override fun step(direction: Int) {
                    calls += "step $direction"
                }
            },
        )

    private fun show(
        status: PlaybackStatus = PlaybackStatus.Playing,
        previous: String? = "Earlier reply",
        next: String? = "Later reply",
    ) = player.show(
        ReplySessionPlayer.Shown(
            PlaybackCurrent("s", 9054, "Both halves are done.", status, positionMs = 65_000, durationMs = 150_000),
            speed = 1.5,
            album = "Backups",
            previousTitle = previous,
            nextTitle = next,
        ),
    )

    @Test
    fun theSystemSeesTheWholeReplyNotTheOnePartTheSpeakerHolds() {
        show()
        assertEquals(150_000L, player.duration)
        assertEquals("Both halves are done.", player.mediaMetadata.title)
        assertEquals("Backups", player.mediaMetadata.albumTitle)
        assertTrue(player.playWhenReady)
        assertEquals(1.5f, player.playbackParameters.speed)
        assertTrue(kotlin.math.abs(player.currentPosition - 65_000L) < 1_000)
    }

    @Test
    fun theSystemsControlsDriveTheEngine() {
        show()
        player.pause()
        player.play()
        player.seekForward()
        player.seekBack()
        player.seekToNext()
        player.seekToPrevious()
        assertEquals(listOf("pause", "play", "skip 10000", "skip -10000", "step 1", "step -1"), calls)
    }

    @Test
    fun nextAndPreviousAreOfferedOnlyWhereANeighbourExists() {
        show(previous = null, next = "Later reply")
        assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
    }

    @Test
    fun withNothingInHandTheSystemSeesNoPlayer() {
        show()
        player.show(null)
        assertEquals(0, player.mediaItemCount)
        assertFalse(player.isCommandAvailable(Player.COMMAND_PLAY_PAUSE))
    }
}
