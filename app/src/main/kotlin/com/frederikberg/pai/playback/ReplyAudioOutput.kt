package com.frederikberg.pai.playback

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.frederikberg.pai.audio.AudioSession
import com.frederikberg.pai.kit.playback.PlaybackOutput
import com.frederikberg.pai.kit.playback.PlaybackOutputException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The speaker behind the playback engine: one segment file at a time in a Media3 player. The audio
 * comes from [AudioSession], which is what keeps a reply going with the screen off and gives way to a
 * call or another app. Everything runs on the main thread, the player's own.
 *
 * Anything that takes the audio away (focus lost for good, headphones unplugged, a call asking for it
 * for a moment) ends in [onInterrupted] with the player paused, after which only a press on Play resumes:
 * a reply that started talking again on its own after a call would be a surprise.
 */
@OptIn(UnstableApi::class)
class ReplyAudioOutput(
    private val session: AudioSession,
) : PlaybackOutput {
    override var onFinished: (() -> Unit)? = null
    override var onInterrupted: (() -> Unit)? = null

    /** Made with the first reply, so a transcript that is only read never builds a player. */
    private var made: ExoPlayer? = null
    private var loading: ((Result<Int>) -> Unit)? = null

    private val listener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_READY -> settle(Result.success(made?.duration?.coerceAtLeast(0)?.toInt() ?: 0))
                    Player.STATE_ENDED -> onFinished?.invoke()
                    else -> Unit
                }
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int,
            ) {
                val taken =
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                if (!playWhenReady && taken) onInterrupted?.invoke()
            }

            override fun onPlaybackSuppressionReasonChanged(reason: Int) {
                if (reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                    made?.pause()
                    onInterrupted?.invoke()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                settle(Result.failure(PlaybackOutputException("This audio could not be played.")))
                // An error while a part plays is the engine's to hear about too.
                onInterrupted?.invoke()
            }
        }

    private fun player(): ExoPlayer = made ?: session.newPlayer().also { it.addListener(listener) }.also { made = it }

    override val positionMs: Int get() = made?.currentPosition?.toInt() ?: 0

    override suspend fun load(
        audio: ByteArray,
        atMs: Int,
        rate: Double,
    ): Int =
        suspendCancellableCoroutine { continuation ->
            settle(Result.failure(PlaybackOutputException("Replaced by another part.")))
            loading = { result -> result.fold(continuation::resume, continuation::resumeWithException) }
            continuation.invokeOnCancellation { loading = null }
            val player = player()
            player.setMediaSource(mp3Source(audio), atMs.toLong())
            player.setPlaybackSpeed(rate.toFloat())
            player.prepare()
        }

    private fun settle(result: Result<Int>) {
        val waiting = loading ?: return
        loading = null
        waiting(result)
    }

    override fun play() {
        val player = made
        if (player == null || player.mediaItemCount == 0) throw PlaybackOutputException("There is no audio to play.")
        player.play()
    }

    override fun pause() {
        made?.pause()
    }

    override fun seekTo(offsetMs: Int) {
        made?.seekTo(offsetMs.toLong())
    }

    override fun setRate(rate: Double) {
        made?.setPlaybackSpeed(rate.toFloat())
    }

    override fun clear() {
        settle(Result.failure(PlaybackOutputException("Replaced by another part.")))
        made?.run {
            stop()
            clearMediaItems()
        }
    }

    /** Ends the player for good; the output is not used afterwards. */
    fun release() {
        made?.release()
        made = null
    }
}
