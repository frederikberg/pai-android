package com.frederikberg.pai.kit.playback

/** The speaker did not take the audio: it could not be decoded or there is nothing loaded. */
class PlaybackOutputException(
    message: String,
) : Exception(message)

/**
 * The one audio player behind the engine: one segment file at a time, replaced by the next. The app
 * implements it over Media3; tests implement it with a fake. Everything happens on the engine's thread.
 */
interface PlaybackOutput {
    /** The loaded segment played to its end. */
    var onFinished: (() -> Unit)?

    /** The system took the audio away for good (another app, the headphones unplugged, the call took focus). */
    var onInterrupted: (() -> Unit)?

    /** Position inside the loaded segment, in milliseconds. */
    val positionMs: Int

    /** Replaces the loaded segment, positions it and answers its measured length in ms (0 when unknown). */
    @Throws(PlaybackOutputException::class)
    suspend fun load(
        audio: ByteArray,
        atMs: Int,
        rate: Double,
    ): Int

    @Throws(PlaybackOutputException::class)
    fun play()

    fun pause()

    fun seekTo(offsetMs: Int)

    fun setRate(rate: Double)

    /** Drops the loaded segment. */
    fun clear()
}
