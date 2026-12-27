package com.frederikberg.pai.kit.dictation

/** How a take's words are written into the draft it dictates into. */
object TakeText {
    /** Marks dictated words in a draft, so the model reading the message knows they were spoken. */
    const val STT_PREFIX = "stt-rec: "

    /** The most of the text before a piece that goes with it, so the server can drop words the piece repeats. */
    const val PREVIOUS_TEXT_CHARS = 50

    /**
     * A take's first words go after what the composer held when it began ([preText]), joined by a space.
     * Text added at the draft's end since (an answer put in by a button) is kept, and the words follow it on
     * a line of their own.
     */
    fun firstWrite(
        preText: String,
        current: String,
        takeText: String,
    ): String {
        if (current.length > preText.length && current.startsWith(preText)) return current.trim() + "\n" + takeText
        return if (preText.isEmpty() || preText.last().isWhitespace()) preText + takeText else "$preText $takeText"
    }

    /**
     * [current] with the take's earlier words ([previous], as last written) replaced by [updated]; null when
     * they are no longer there verbatim (edited, sent, cleared), which leaves the draft as it is. Never
     * appends: appending a take whose words were sent would put them in twice.
     */
    fun heal(
        current: String,
        previous: String,
        updated: String,
    ): String? {
        if (previous.isEmpty()) return null
        // The newest take is the last one in the text: an earlier one may have begun with the same words.
        val at = current.lastIndexOf(previous)
        if (at < 0) return null
        return current.substring(0, at) + updated + current.substring(at + previous.length)
    }

    /**
     * [current] without the take's words ([written], as last written), which went after [preText]; as it is when they
     * are no longer there verbatim.
     */
    fun remove(
        current: String,
        preText: String,
        written: String,
    ): String {
        val without = heal(current, written, "") ?: return current
        return if (without.trimEnd() == preText.trimEnd()) preText else without
    }

    /** Segments in spoken order, then the partial being spoken, as one line of words. */
    fun compose(
        segments: List<Pair<Int, String>>,
        partial: String,
    ): String =
        (segments.sortedBy { it.first }.map { it.second } + partial)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /**
     * Splits text around its dictation markers, for a bubble that draws each marker as a microphone sign rather
     * than as the raw prefix. A marker counts only at a word boundary — start of text or after whitespace — and
     * outside a fenced code block; in the middle of a word or inside code it stays text, because there it was
     * typed and not dictated.
     *
     * The words after a marker keep their own leading whitespace, so the text segments joined together read
     * exactly as the message without its markers.
     */
    fun splitSttMarkers(text: String): List<SttSegment> {
        val segments = mutableListOf<SttSegment>()
        var last = 0
        for (fence in CODE_FENCE.findAll(text)) {
            if (fence.range.first > last) splitOutsideFence(text.substring(last, fence.range.first), segments)
            segments += SttSegment(SttKind.Text, fence.value)
            last = fence.range.last + 1
        }
        if (last < text.length) splitOutsideFence(text.substring(last), segments)
        return segments
    }

    /**
     * Text with every dictation marker removed, for a place that shows the words a bubble shows once each marker
     * is drawn as a microphone sign — the sign itself is not text, so a search hit is counted and marked at the
     * same place in both.
     */
    fun sttMarkersStripped(text: String): String =
        splitSttMarkers(text).joinToString("") { if (it.kind == SttKind.Text) it.text else "" }

    private fun splitOutsideFence(
        part: String,
        segments: MutableList<SttSegment>,
    ) {
        var last = 0
        for (match in STT_MARKER.findAll(part)) {
            val markerAt = match.range.first + match.groupValues[1].length
            if (markerAt > last) segments += SttSegment(SttKind.Text, part.substring(last, markerAt))
            segments += SttSegment(SttKind.Dictated, "")
            last = markerAt + STT_PREFIX.length
        }
        if (last < part.length) segments += SttSegment(SttKind.Text, part.substring(last))
    }

    private val CODE_FENCE = Regex("""`{3,}[\s\S]*?`{3,}""")
    private val STT_MARKER = Regex("""(^|\s)${Regex.escape(STT_PREFIX)}""")
}

/** One piece of a message's text, split around its dictation markers; [SttKind.Dictated] marks where one stood. */
enum class SttKind {
    Text,
    Dictated,
}

/** A piece of [TakeText.splitSttMarkers]: the words, or a marker that a bubble draws as a microphone sign. */
data class SttSegment(
    val kind: SttKind,
    val text: String,
)
