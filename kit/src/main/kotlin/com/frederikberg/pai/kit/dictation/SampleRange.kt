package com.frederikberg.pai.kit.dictation

/** A stretch of a take, in 16 kHz samples from its first one, half-open: [start] is in it, [end] is not. */
data class SampleRange(
    val start: Int,
    val end: Int,
) {
    val length: Int get() = end - start

    companion object {
        /** [ranges] sorted, with overlapping and touching ones joined and empty ones dropped. */
        fun merge(ranges: List<SampleRange>): List<SampleRange> {
            val merged = mutableListOf<SampleRange>()
            ranges.filter { it.end > it.start }.sortedBy { it.start }.forEach { range ->
                val last = merged.lastOrNull()
                if (last != null && range.start <= last.end) {
                    merged[merged.lastIndex] = SampleRange(last.start, maxOf(last.end, range.end))
                } else {
                    merged += range
                }
            }
            return merged
        }

        /** What of `[0, end)` none of [covered] reaches. */
        fun gaps(
            end: Int,
            covered: List<SampleRange>,
        ): List<SampleRange> {
            val gaps = mutableListOf<SampleRange>()
            var at = 0
            merge(covered).forEach { range ->
                if (range.start > at) gaps += SampleRange(at, minOf(range.start, end))
                at = maxOf(at, range.end)
            }
            if (at < end) gaps += SampleRange(at, end)
            return gaps.filter { it.end > it.start }
        }

        /** What of [ranges] none of [removed] reaches. */
        fun subtract(
            ranges: List<SampleRange>,
            removed: List<SampleRange>,
        ): List<SampleRange> =
            merge(ranges).flatMap { range ->
                val holes = gaps(range.end, merge(removed).filter { it.end > range.start && it.start < range.end })
                holes.mapNotNull { hole ->
                    SampleRange(maxOf(hole.start, range.start), hole.end).takeIf { it.end > it.start }
                }
            }
    }
}
