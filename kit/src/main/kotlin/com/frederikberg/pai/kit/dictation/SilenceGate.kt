package com.frederikberg.pai.kit.dictation

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/** Whether the gate adapts its threshold to the room or uses a fixed one. */
enum class SilenceGateMode { Auto, Manual }

/** The device's silence gate setting: a property of this phone's microphones and rooms, never synced. */
data class SilenceGateSettings(
    val enabled: Boolean = true,
    val mode: SilenceGateMode = SilenceGateMode.Auto,
    /** dBFS, used only in [SilenceGateMode.Manual]. */
    val manualThresholdDb: Int = SilenceGate.MANUAL_DEFAULT_DB,
)

/**
 * The client half of withheld silence: measures every frame about to go up the voice socket and, after a
 * sustained quiet stretch, stops sending until speech returns, keeping the last second so the first word
 * after the quiet is never cut. The server keeps its transcription open meanwhile; it only needs the
 * `silence` frame this produces.
 *
 * The same algorithm runs in the web app, the iPhone app and the desktop dictation tool, held together by
 * the same test vectors rather than shared code. Every timer counts milliseconds of audio, never frames,
 * because each client delivers frames of a different size.
 *
 * Fed by one caller in order: it sends what comes back, in order.
 */
class SilenceGate(
    val settings: SilenceGateSettings,
) {
    /** One frame as it would go up the socket, its level measured once. */
    data class Frame(
        val offset: Int,
        val samples: ShortArray,
    ) {
        val levelDb: Double = levelDb(samples)
        val endOffset: Int get() = offset + samples.size
        internal val durationMs: Double get() = samples.size * 1000.0 / VoiceFrames.UPLINK_HZ

        override fun equals(other: Any?): Boolean =
            other is Frame && other.offset == offset && other.samples.contentEquals(samples)

        override fun hashCode(): Int = 31 * offset + samples.contentHashCode()
    }

    /** What to send for one input, in order: [send] first, then, when set, the `silence` frame at [silenceAt]. */
    data class Output(
        val send: List<Frame> = emptyList(),
        val silenceAt: Int? = null,
    )

    /** What the server last said (`silence_allowed`): withholding never starts while false, and stops when it turns false. */
    var allowed = false
        private set
    var isWithholding = false
        private set

    /** The end of the last frame sent before withholding began: the `silence` frame's `at_sample`. */
    private var withheldFrom: Int? = null
    private val finishedWithheld = mutableListOf<SampleRange>()
    private var capturedEnd = 0
    private val room = RoomFloor()
    private var quietMs = 0.0
    private var aboveRunMs = 0.0
    private val ring = ArrayDeque<Frame>()

    /**
     * Every finished withheld stretch of the take, from where withholding began to the first sample that
     * went up again, or to the end of what was captured. Kept across [reset]: the gate lives one take.
     */
    val withheldRanges: List<SampleRange> get() = finishedWithheld.toList()

    /** The stretch being withheld right now, up to the pre-roll the ring still holds; null while streaming. */
    val openWithheldRange: SampleRange?
        get() {
            val from = withheldFrom ?: return null
            if (!isWithholding) return null
            return SampleRange(from, max(from, ring.firstOrNull()?.offset ?: capturedEnd))
        }

    /** Where the pre-roll ring starts while withholding: audio from here on may still go up live. */
    val heldBackFrom: Int? get() = if (isWithholding) ring.firstOrNull()?.offset ?: capturedEnd else null

    /** Back to streaming with no memory of the room: on every `ready`, and when the microphone changes. */
    fun reset() {
        closeWithheld(capturedEnd)
        isWithholding = false
        withheldFrom = null
        room.reset()
        quietMs = 0.0
        aboveRunMs = 0.0
        ring.clear()
    }

    /** The server's `silence_allowed`; turning false while withholding resumes at once, sending the ring. */
    fun setAllowed(allowed: Boolean): Output {
        this.allowed = allowed
        if (allowed || !isWithholding) return Output()
        return Output(send = resume())
    }

    fun push(
        offset: Int,
        samples: ShortArray,
    ): Output {
        val frame = Frame(offset, samples)
        capturedEnd = max(capturedEnd, frame.endOffset)
        if (settings.mode == SilenceGateMode.Auto) room.observe(frame.levelDb, frame.durationMs)
        val (open, close) = thresholds()

        if (isWithholding) {
            ring.addLast(frame)
            trimRing()
            aboveRunMs = if (frame.levelDb >= open) aboveRunMs + frame.durationMs else 0.0
            val resume =
                aboveRunMs >= ONSET_MS ||
                    frame.levelDb >= open + LOUD_ONSET_DB ||
                    !allowed ||
                    !settings.enabled ||
                    (settings.mode == SilenceGateMode.Auto && !floorPermitsWithholding())
            return if (resume) Output(send = resume()) else Output()
        }

        quietMs = if (isQuiet(frame, close)) quietMs + frame.durationMs else 0.0
        if (!settings.enabled || !allowed || quietMs < QUIET_WINDOW_MS) return Output(send = listOf(frame))
        if (settings.mode == SilenceGateMode.Auto && (!room.isMeasured || !floorPermitsWithholding())) {
            return Output(send = listOf(frame))
        }
        isWithholding = true
        withheldFrom = frame.endOffset
        aboveRunMs = 0.0
        ring.clear()
        return Output(send = listOf(frame), silenceAt = frame.endOffset)
    }

    /** At stop while withholding: the ring goes out only when it caught the start of speech. */
    fun stopFlush(): List<Frame> {
        if (!isWithholding) return emptyList()
        val open = thresholds().first
        val flushed = if (ring.any { it.levelDb >= open }) ring.toList() else emptyList()
        flushed.firstOrNull()?.let { closeWithheld(it.offset) }
        reset()
        return flushed
    }

    private fun closeWithheld(end: Int) {
        val from = withheldFrom ?: return
        if (from < end) finishedWithheld += SampleRange(from, end)
        withheldFrom = null
    }

    private fun resume(): List<Frame> {
        closeWithheld(ring.firstOrNull()?.offset ?: capturedEnd)
        val flushed = ring.toList()
        isWithholding = false
        withheldFrom = null
        ring.clear()
        quietMs = 0.0
        aboveRunMs = 0.0
        return flushed
    }

    private fun floorPermitsWithholding() = room.floorDb <= AUTO_MAX_FLOOR_DB

    /**
     * Below the close threshold and, in auto mode, below the loud-room ceiling: at the start of a take the
     * floor is the speech level itself, and without the ceiling the opening sentence would count as quiet.
     */
    private fun isQuiet(
        frame: Frame,
        close: Double,
    ): Boolean = frame.levelDb < close && (settings.mode == SilenceGateMode.Manual || frame.levelDb < AUTO_MAX_FLOOR_DB)

    private fun thresholds(): Pair<Double, Double> {
        val open =
            when (settings.mode) {
                SilenceGateMode.Manual -> settings.manualThresholdDb.toDouble()
                SilenceGateMode.Auto -> speechThresholdDb(room.floorDb)
            }
        return open to open - HYSTERESIS_DB
    }

    /** Keeps the shortest suffix of whole frames that still holds the pre-roll. */
    private fun trimRing() {
        var total = ring.sumOf { it.durationMs }
        while (ring.isNotEmpty() && total - ring.first().durationMs >= PREROLL_MS) {
            total -= ring.removeFirst().durationMs
        }
    }

    companion object {
        const val QUIET_WINDOW_MS = 5000.0
        const val PREROLL_MS = 1000.0
        const val FLOOR_WINDOW_MS = 8000.0
        const val FLOOR_PERCENTILE = 0.10
        const val FLOOR_MIN_HISTORY_MS = 1000.0
        const val AUTO_MARGIN_DB = 8.0

        /** Below this a 100 ms frame is a few least-significant bits: rounding, not sound. */
        const val AUTO_OPEN_MIN_DB = -80.0

        /** A floor above this is a loud room, where withholding would risk cutting speech: the gate never withholds there. */
        const val AUTO_MAX_FLOOR_DB = -50.0
        const val HYSTERESIS_DB = 3.0
        const val ONSET_MS = 150.0
        const val LOUD_ONSET_DB = 10.0
        const val MANUAL_DEFAULT_DB = -45
        const val SILENT_DB = -100.0

        /** The level that counts as speech in a room whose floor is [floorDb]. */
        fun speechThresholdDb(floorDb: Double): Double = max(floorDb + AUTO_MARGIN_DB, AUTO_OPEN_MIN_DB)

        /** RMS of [samples] in dBFS, [SILENT_DB] for nothing at all. */
        fun levelDb(samples: ShortArray): Double {
            if (samples.isEmpty()) return SILENT_DB
            var sum = 0.0
            samples.forEach {
                val value = it / 32768.0
                sum += value * value
            }
            return 20 * log10(max(sqrt(sum / samples.size), 1e-5))
        }
    }
}

/**
 * The room's level: a duration-weighted low percentile of the recent frame levels. Speech leaves gaps
 * between words, so the low percentile is the room even while someone talks without pause.
 */
internal class RoomFloor {
    private val history = ArrayDeque<Pair<Double, Double>>()

    private val historyMs: Double get() = history.sumOf { it.second }

    val isMeasured: Boolean get() = historyMs >= SilenceGate.FLOOR_MIN_HISTORY_MS

    fun observe(
        levelDb: Double,
        durationMs: Double,
    ) {
        history.addLast(levelDb to durationMs)
        var total = historyMs
        while (history.isNotEmpty() && total - history.first().second >= SilenceGate.FLOOR_WINDOW_MS) {
            total -= history.removeFirst().second
        }
    }

    val floorDb: Double
        get() {
            val total = historyMs
            if (total <= 0) return SilenceGate.SILENT_DB
            val sorted = history.sortedBy { it.first }
            var cumulative = 0.0
            for ((level, duration) in sorted) {
                cumulative += duration
                if (cumulative >= total * SilenceGate.FLOOR_PERCENTILE) return level
            }
            return sorted.last().first
        }

    fun reset() = history.clear()
}
