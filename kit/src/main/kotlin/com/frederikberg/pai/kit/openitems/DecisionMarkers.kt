package com.frederikberg.pai.kit.openitems

/** An open item a reply embeds, by where it sits in the reply. */
sealed interface ItemMarker {
    /** A decision, by its number in the session. */
    data class Decision(
        val number: Int,
    ) : ItemMarker

    /** A suggestion, by its number in the session. */
    data class Suggestion(
        val number: Int,
    ) : ItemMarker

    /** A block written into the reply itself, by its position among the reply's blocks, with its lines as written. */
    data class Block(
        val position: Int,
        val text: String,
    ) : ItemMarker
}

/** A reply cut where it embeds open items: markdown between them, and the items themselves. */
sealed interface ReplyPart {
    data class Text(
        val markdown: String,
    ) : ReplyPart

    data class Item(
        val marker: ItemMarker,
    ) : ReplyPart
}

/** A decision block read for drawing it without its card: the title and the lines after it as markdown. */
data class BlockText(
    val title: String,
    val body: String,
)

/**
 * Finds the open items a reply embeds. A line that is exactly `{{D<n>}}` or `{{S<n>}}` (up to three
 * spaces of indent, trailing spaces or tabs allowed) stands for the session's decision or suggestion
 * `n`. A decision block, a line opening `> [!decision] Title` and the `>` lines after it, is the
 * decision written out in the reply; the server makes it the session's card and remembers which of
 * the reply's blocks it is, counted in reading order from 0 whether or not it made a card. Inside a
 * fenced code block both are code and stay text. Where a fence and a block are is read as the server
 * reads them, held to it by the shared case table in `decision-blocks.json`.
 */
object DecisionMarkers {
    private val callouts = listOf("decision", "act", "suggestion", "more")
    private val titleMarks = Regex("""\s*\{(?:#[^}\s]+|blocks)\}\s*""", RegexOption.IGNORE_CASE)

    /**
     * [text] cut at its open items: the markdown between them and the items, in order. A chunk that is
     * only whitespace is dropped; text without a marker is one part.
     */
    fun split(text: String): List<ReplyPart> {
        if (!text.contains("{{D") && !text.contains("{{S") && !text.contains("[!")) {
            return listOf(ReplyPart.Text(text))
        }
        val parts = mutableListOf<ReplyPart>()
        var chunk = mutableListOf<String>()
        var fence: String? = null

        fun flush() {
            val joined = chunk.joinToString("\n")
            if (joined.isNotBlank()) parts += ReplyPart.Text(joined)
            chunk = mutableListOf()
        }

        var position = 0
        val lines = text.split("\n")
        var index = 0
        while (index < lines.size) {
            val line = lines[index++]
            val open = fence
            if (open != null) {
                if (fenceRun(line)?.startsWith(open) == true) fence = null
                chunk += line
                continue
            }
            val opened = fenceRun(line)
            if (opened != null) {
                fence = opened
                chunk += line
                continue
            }
            val kind = calloutKind(line)
            if (kind != null) {
                val block = mutableListOf(line)
                while (index < lines.size && lines[index].startsWith(">")) block += lines[index++]
                if (kind == "decision") {
                    flush()
                    parts += ReplyPart.Item(ItemMarker.Block(position++, block.joinToString("\n")))
                } else {
                    chunk += block
                }
                continue
            }
            val decision = markerNumber(line, 'D')
            if (decision != null) {
                flush()
                parts += ReplyPart.Item(ItemMarker.Decision(decision))
                continue
            }
            val suggestion = markerNumber(line, 'S')
            if (suggestion != null) {
                flush()
                parts += ReplyPart.Item(ItemMarker.Suggestion(suggestion))
                continue
            }
            chunk += line
        }
        flush()
        return parts
    }

    /** [text] without its marker lines, for a place that draws no card, such as the notification list. */
    fun withoutMarkers(text: String): String =
        split(text).filterIsInstance<ReplyPart.Text>().joinToString("\n") { it.markdown }

    /** A block's lines as written, read for drawing before its card is known. */
    fun readBlock(text: String): BlockText {
        val lines = text.split("\n")
        val title =
            lines
                .firstOrNull()
                ?.let { calloutHead(it, "decision") }
                ?.let(::withoutTitleMarks)
                .orEmpty()
        val body =
            lines.drop(1).joinToString("\n") { line ->
                if (!line.startsWith(">")) {
                    line
                } else {
                    line.drop(1).let { if (it.startsWith(" ")) it.drop(1) else it }
                }
            }
        return BlockText(title, body.trim())
    }

    /** The lowercased kind of a callout a line opens, null for any other line. */
    private fun calloutKind(line: String): String? = callouts.firstOrNull { calloutHead(line, it) != null }

    /** The text after `> [!kind]` on a callout's first line, null when the line opens none. */
    private fun calloutHead(
        line: String,
        kind: String,
    ): String? {
        if (!line.startsWith(">")) return null
        var rest = line.drop(1)
        if (rest.firstOrNull()?.isWhitespace() == true) rest = rest.drop(1)
        val tag = "[!$kind]"
        if (!rest.lowercase().startsWith(tag)) return null
        rest = rest.drop(tag.length)
        if (rest.firstOrNull() == '+' || rest.firstOrNull() == '-') rest = rest.drop(1)
        return rest.trimStart(' ', '\t')
    }

    /**
     * The run of three or more backticks or tildes a line starts with after any indent, null when it
     * starts with none. A fence opens on such a line however indented and closes on the first later
     * line starting with the same run: this is the server's reading, which differs from markdown's.
     */
    private fun fenceRun(line: String): String? {
        val rest = line.trimStart()
        val first = rest.firstOrNull() ?: return null
        if (first != '`' && first != '~') return null
        val run = rest.takeWhile { it == first }
        return run.takeIf { it.length >= 3 }
    }

    private fun withoutTitleMarks(title: String): String = title.replace(titleMarks, " ").trim(' ', '\t')

    /** The number of a line that is exactly `{{<letter><n>}}`, trailing spaces or tabs allowed. */
    private fun markerNumber(
        line: String,
        letter: Char,
    ): Int? {
        val indent = line.takeWhile { it == ' ' }.length
        if (indent > 3) return null
        var rest = line.drop(indent)
        if (!rest.startsWith("{{$letter")) return null
        rest = rest.drop(3)
        val digits = rest.takeWhile { it in '0'..'9' }
        val number = digits.toIntOrNull() ?: return null
        rest = rest.drop(digits.length)
        if (!rest.startsWith("}}")) return null
        return number.takeIf { rest.drop(2).all { it == ' ' || it == '\t' } }
    }
}
