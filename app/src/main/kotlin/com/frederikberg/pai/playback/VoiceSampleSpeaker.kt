package com.frederikberg.pai.playback

import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.frederikberg.pai.audio.AudioSession
import com.frederikberg.pai.kit.playback.PlaybackOutputException
import com.frederikberg.pai.kit.playback.VoiceSamplePlayer

/** The speaker behind the Try button: one short sample in a player of its own, so trying a voice never replaces the reply in hand. */
@OptIn(UnstableApi::class)
class VoiceSampleSpeaker(
    private val session: AudioSession,
) : VoiceSamplePlayer {
    override var onFinished: (() -> Unit)? = null

    private var player: ExoPlayer? = null

    override fun play(audio: ByteArray) {
        val next =
            player ?: session.newPlayer().also { created ->
                created.addListener(
                    object : Player.Listener {
                        override fun onPlaybackStateChanged(state: Int) {
                            if (state == Player.STATE_ENDED) onFinished?.invoke()
                        }

                        override fun onPlayerError(error: PlaybackException) = onFinished?.invoke() ?: Unit
                    },
                )
                player = created
            }
        try {
            next.setMediaSource(mp3Source(audio))
            next.prepare()
            next.play()
        } catch (e: IllegalStateException) {
            throw PlaybackOutputException("The sample could not be played.")
        }
    }

    override fun stop() {
        player?.stop()
    }

    /** Ends the player; the speaker is not used afterwards. */
    fun release() {
        player?.release()
        player = null
    }
}
