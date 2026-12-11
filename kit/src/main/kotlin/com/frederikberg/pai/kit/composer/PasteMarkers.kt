package com.frederikberg.pai.kit.composer

/**
 * A pasted image leaves a marker in the composer text where it was pasted, so the message can say
 * which screenshot it means at that point. The marker and the file share a name: `[📎 paste-2]` in
 * the text, a file uploaded as `paste-2.png`; nothing on the server knows about markers. The web
 * composer and the iPhone app write the same markers, so a draft started on one device numbers on
 * correctly on the other.
 */
object PasteMarkers {
    private val markerNumber = Regex("""\[📎 paste-(\d+)]""")
    private val fileNumber = Regex("""(?:^|-)paste-(\d+)\.[^.]*$""")

    /**
     * The number the next pasted image takes: one past the highest in use, by a marker still in the
     * text or a file still attached, so removing either half alone never hands its number on.
     */
    fun nextNumber(
        text: String,
        filenames: List<String>,
    ): Int {
        val inText = markerNumber.findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }
        val inFiles =
            filenames.flatMap { name ->
                fileNumber.findAll(name).mapNotNull { it.groupValues[1].toIntOrNull() }
            }
        return ((inText + inFiles).maxOrNull() ?: 0) + 1
    }

    /** Names for a paste of several images, numbered on from what the draft uses, and their markers as one string. */
    fun name(
        originals: List<String>,
        text: String,
        filenames: List<String>,
    ): Pair<List<String>, String> {
        val first = nextNumber(text, filenames)
        val numbers = originals.indices.map { first + it }
        return numbers.zip(originals).map { (n, original) -> filename(n, original) } to
            numbers.joinToString(" ") { marker(it) }
    }

    fun marker(number: Int) = "[📎 paste-$number]"

    /** `paste-<n>` with the original's extension, so the type it is served back as is kept. */
    fun filename(
        number: Int,
        original: String,
    ): String {
        val ext = original.substringAfterLast('.', "").takeIf { original.contains('.') && it.isNotEmpty() }
        return if (ext == null) "paste-$number" else "paste-$number.$ext"
    }

    /**
     * [insert] in place of `[start, end)`, with a space on either side unless the neighbour is already
     * whitespace or the edge of the text, so a marker never fuses with the word beside it. Answers the
     * new text and the caret, just past the insert.
     */
    fun insert(
        insert: String,
        text: String,
        start: Int,
        end: Int,
    ): Pair<String, Int> {
        val from = start.coerceIn(0, text.length)
        val to = end.coerceIn(from, text.length)
        val lead = if (from > 0 && !text[from - 1].isWhitespace()) " " else ""
        val trail = if (to < text.length && !text[to].isWhitespace()) " " else ""
        return text.substring(0, from) + lead + insert + trail + text.substring(to) to
            from + lead.length + insert.length
    }
}
