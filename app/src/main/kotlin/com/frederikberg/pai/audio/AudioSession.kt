package com.frederikberg.pai.audio

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The one place that decides how the app uses the phone's audio. Every player the app makes comes from
 * [newPlayer], so they all speak as spoken media, take and give back audio focus the same way, pause
 * when headphones are unplugged and keep the CPU awake while the screen is off. Anything that listens
 * through the microphone (dictation, a call) says so with [beginCapture]; a reply being read aloud
 * pauses while one is held, because the speaker's voice would reach the microphone.
 */
class AudioSession(
    private val context: Context,
) {
    private val attributes: AudioAttributes =
        AudioAttributes
            .Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()

    /** A player that follows this session's rules. The caller releases it. */
    fun newPlayer(): ExoPlayer =
        ExoPlayer
            .Builder(context)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

    private val _captureHolds = MutableStateFlow(0)

    /** How many holds from [beginCapture] are open; the microphone is in use while it is above zero. */
    val captureHolds: StateFlow<Int> = _captureHolds.asStateFlow()

    /** The microphone is in use until the returned hold is closed; closing it twice counts once. */
    fun beginCapture(): AutoCloseable {
        _captureHolds.update { it + 1 }
        val open = AtomicBoolean(true)
        return AutoCloseable { if (open.getAndSet(false)) _captureHolds.update { it - 1 } }
    }
}
