package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.contract.PlaybackManifest
import kotlin.math.roundToInt

/** The arithmetic of a reply made of segments, the same as the web player's and the iPhone's. */
object PlaybackModel {
    /** How far ahead of a segment's end the next one is fetched, and so synthesised. */
    const val PREFETCH_AHEAD_MS = 15_000

    /** The step of the skip buttons, the lock screen's and the headset's. */
    const val SKIP_MS = 10_000

    val speeds: List<Double> = listOf(0.75, 1.0, 1.25, 1.5, 2.0)

    /** Each segment's length: the measured one once it is known, else the server's, else its estimate. */
    fun segmentDurationsMs(
        manifest: PlaybackManifest,
        measured: Map<Int, Int>,
    ): List<Int> = manifest.segments.map { measured[it.index] ?: it.durationMs ?: it.estMs }

    /** Which segment a position inside the whole reply falls in, and how far into it. */
    fun locate(
        durationsMs: List<Int>,
        positionMs: Int,
    ): Pair<Int, Int> {
        val last = durationsMs.size - 1
        var rest = positionMs.coerceAtLeast(0)
        for (index in 0 until last.coerceAtLeast(0)) {
            if (rest < durationsMs[index]) return index to rest
            rest -= durationsMs[index]
        }
        return last.coerceAtLeast(0) to rest.coerceAtMost(durationsMs.lastOrNull() ?: 0)
    }

    /** Where a time inside one segment sits in the whole reply. */
    fun positionOf(
        durationsMs: List<Int>,
        index: Int,
        offsetMs: Int,
    ): Int = durationsMs.take(index).sum() + offsetMs

    /** `m:ss`. */
    fun formatClock(ms: Int): String {
        val total = (ms / 1000.0).roundToInt().coerceAtLeast(0)
        return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
    }

    /** A speed as the buttons name it: `1×`, `1.25×`. */
    fun speedLabel(speed: Double): String =
        (if (speed % 1.0 == 0.0) speed.toInt().toString() else speed.toString()) + "×"
}
