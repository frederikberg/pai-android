package com.frederikberg.pai.playback

import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.playback.PlaybackStatus
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.math.abs

/**
 * The reply in hand as the system sees a player: what the notification, the lock screen, a headset and
 * a watch show and drive. It plays nothing itself. Its state is the engine's (the whole reply, not the
 * one part the speaker holds), and every command goes back to the engine through [Transport], so the
 * system's Play, Skip and Next do what the buttons in the app do.
 *
 * The playlist is the reply before, the reply in hand and the reply after, which is what gives the
 * system's controls Previous and Next only where a neighbour exists.
 */
@OptIn(UnstableApi::class)
class ReplySessionPlayer(
    looper: Looper,
    private val transport: Transport,
) : SimpleBasePlayer(looper) {
    interface Transport {
        fun play()

        fun pause()

        fun seekTo(positionMs: Int)

        fun skip(deltaMs: Int)

        /** The reply before (-1) or after (+1) the one in hand. */
        fun step(direction: Int)
    }

    /** What the player shows now. */
    data class Shown(
        val current: PlaybackCurrent,
        val speed: Double,
        val album: String?,
        val previousTitle: String?,
        val nextTitle: String?,
    )

    private var shown: Shown? = null
    private var shownAt = 0L

    /** Takes what the engine now says, and tells the system only when it is more than the position moving on. */
    fun show(next: Shown?) {
        val before = shown
        val moved = before == null || next == null || next.current.positionMs != before.current.positionMs
        val expected =
            before?.let {
                it.current.positionMs +
                    if (it.current.status == PlaybackStatus.Playing) elapsedMs(it.speed) else 0
            }
        val significant =
            before?.copy(current = before.current.copy(positionMs = 0)) !=
                next?.copy(current = next.current.copy(positionMs = 0)) ||
                (moved && expected != null && next != null && abs(expected - next.current.positionMs) > JUMP_MS)
        shown = next
        shownAt = SystemClock.elapsedRealtime()
        if (significant) invalidateState()
    }

    private fun elapsedMs(speed: Double): Int = ((SystemClock.elapsedRealtime() - shownAt) * speed).toInt()

    override fun getState(): State {
        val now = shown ?: return State.Builder().setAvailableCommands(Player.Commands.EMPTY).build()
        val current = now.current
        val playing = current.status == PlaybackStatus.Playing
        val commands =
            Player.Commands
                .Builder()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_GET_METADATA,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_BACK,
                    Player.COMMAND_SEEK_FORWARD,
                ).apply {
                    if (now.previousTitle != null) {
                        addAll(Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    }
                    if (now.nextTitle !=
                        null
                    ) {
                        addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    }
                }.build()
        val items = ArrayList<MediaItemData>(3)
        now.previousTitle?.let { items += neighbour(now, it, "previous") }
        val currentIndex = items.size
        items += reply(now)
        now.nextTitle?.let { items += neighbour(now, it, "next") }
        return State
            .Builder()
            .setAvailableCommands(commands)
            .setPlaylist(ImmutableList.copyOf(items))
            .setCurrentMediaItemIndex(currentIndex)
            .setPlayWhenReady(current.isPlayingOrStarting, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(
                if (current.status ==
                    PlaybackStatus.Loading
                ) {
                    Player.STATE_BUFFERING
                } else {
                    Player.STATE_READY
                },
            ).setPlaybackParameters(PlaybackParameters(now.speed.toFloat()))
            // Previous always goes to the reply before; restarting this one is the scrubber's job.
            .setMaxSeekToPreviousPositionMs(Long.MAX_VALUE)
            .setSeekBackIncrementMs(PlaybackModel.SKIP_MS.toLong())
            .setSeekForwardIncrementMs(PlaybackModel.SKIP_MS.toLong())
            .setContentPositionMs(
                if (playing) {
                    PositionSupplier.getExtrapolating(current.positionMs.toLong(), now.speed.toFloat())
                } else {
                    PositionSupplier.getConstant(current.positionMs.toLong())
                },
            ).build()
    }

    private fun reply(now: Shown): MediaItemData =
        MediaItemData
            .Builder("reply-${now.current.messageId}")
            .setMediaItem(MediaItem.Builder().setMediaId(now.current.messageId.toString()).build())
            .setMediaMetadata(metadata(now.current.title, now.album))
            .setDurationUs(if (now.current.durationMs > 0) now.current.durationMs * 1000L else C.TIME_UNSET)
            .setIsSeekable(now.current.durationMs > 0)
            .build()

    private fun neighbour(
        now: Shown,
        title: String,
        side: String,
    ): MediaItemData =
        MediaItemData
            .Builder("$side-${now.current.messageId}")
            .setMediaItem(MediaItem.Builder().setMediaId("$side-${now.current.messageId}").build())
            .setMediaMetadata(metadata(title, now.album))
            .build()

    private fun metadata(
        title: String,
        album: String?,
    ): MediaMetadata =
        MediaMetadata
            .Builder()
            .setTitle(title)
            .setArtist(ARTIST)
            .setAlbumTitle(album)
            .build()

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) transport.play() else transport.pause()
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        transport.pause()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(
        mediaItemIndex: Int,
        positionMs: Long,
        seekCommand: Int,
    ): ListenableFuture<*> {
        val here = if (shown?.previousTitle != null) 1 else 0
        when {
            seekCommand == Player.COMMAND_SEEK_BACK -> transport.skip(-PlaybackModel.SKIP_MS)
            seekCommand == Player.COMMAND_SEEK_FORWARD -> transport.skip(PlaybackModel.SKIP_MS)
            mediaItemIndex != C.INDEX_UNSET && mediaItemIndex > here -> transport.step(1)
            mediaItemIndex != C.INDEX_UNSET && mediaItemIndex < here -> transport.step(-1)
            else -> transport.seekTo(positionMs.coerceAtLeast(0).toInt())
        }
        return Futures.immediateVoidFuture()
    }

    private companion object {
        const val ARTIST = "PAI"

        /** A position that differs from where the notification would have it by more than this is told to the system. */
        const val JUMP_MS = 1_500
    }
}
