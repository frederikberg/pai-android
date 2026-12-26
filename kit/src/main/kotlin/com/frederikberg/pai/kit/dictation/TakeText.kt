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
}
