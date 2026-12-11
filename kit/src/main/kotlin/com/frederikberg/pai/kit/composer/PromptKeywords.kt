package com.frederikberg.pai.kit.composer

/**
 * Words Claude Code reads in a prompt as an instruction to itself (`ultrathink` raises the turn's
 * reasoning, `ultracode` asks for a workflow), found the way its own keyword detector finds them.
 *
 * A keyword is a whole word in any case (ASCII letters, digits and `_` make a word), also among a
 * slash command's arguments; a word inside a quoted or bracketed span (`"…"`, `'…'`, backticks,
 * `[…]`, `{…}`, `(…)`, `<tag>…</tag>`) is quoted rather than asked for; and one glued to a path or a
 * hyphenated term is not a word of its own. The web composer and the iPhone app answer the same.
 * Offsets are string indices (UTF-16 units).
 */
object PromptKeywords {
    data class Match(
        /** The keyword as listed, lowercase, whatever case the text has it in. */
        val word: String,
        val start: Int,
        val end: Int,
    )

    val keywords = listOf("ultrathink", "ultracode")

    private val closer =
        mapOf('`' to '`', '"' to '"', '<' to '>', '{' to '}', '[' to ']', '(' to ')', '\'' to '\'')

    /** Every keyword occurrence Claude Code would act on, in order. */
    fun find(text: String): List<Match> {
        val spans = quotedSpans(text)
        val found = mutableListOf<Match>()
        var index = 0
        var spanCursor = 0
        while (index < text.length) {
            val word = keywordAt(index, text)
            if (word == null) {
                index++
                continue
            }
            val end = index + word.length
            val start = index
            index = end
            while (spanCursor < spans.size && spans[spanCursor].last < start) spanCursor++
            if (spanCursor < spans.size && spans[spanCursor].first <= start) continue
            if (start > 0 && text[start - 1] in "/\\-") continue
            if (end < text.length) {
                val after = text[end]
                if (after in "/\\-?") continue
                if (after == '.' && end + 1 < text.length && isWordCharacter(text[end + 1])) continue
            }
            found += Match(word, start, end)
        }
        return found
    }

    /** Each keyword the text names, once, in the order it first appears. */
    fun words(text: String): List<String> = find(text).map { it.word }.distinct()

    private fun keywordAt(
        index: Int,
        text: String,
    ): String? {
        if (index > 0 && isAsciiWord(text[index - 1])) return null
        return keywords.firstOrNull { word ->
            val end = index + word.length
            end <= text.length &&
                text.regionMatches(index, word, 0, word.length, ignoreCase = true) &&
                word.indices.all { text[index + it].isAscii() } &&
                (end == text.length || !isAsciiWord(text[end]))
        }
    }

    /** Index ranges (inclusive) of every span the text quotes. */
    private fun quotedSpans(text: String): List<IntRange> {
        val spans = mutableListOf<IntRange>()
        var open: Char? = null
        var spanStart = 0
        for (i in text.indices) {
            val c = text[i]
            val opener = open
            if (opener != null) {
                if (opener == '[' && c == '[') {
                    spanStart = i
                    continue
                }
                if (c != closer[opener]) continue
                if (opener == '\'' && i + 1 < text.length && isWordCharacter(text[i + 1])) continue
                spans += spanStart..i
                open = null
            } else if (c == '<') {
                if (i + 1 < text.length && (isAsciiLetter(text[i + 1]) || text[i + 1] == '/')) {
                    open = c
                    spanStart = i
                }
            } else if (c == '\'') {
                if (i == 0 || !isWordCharacter(text[i - 1])) {
                    open = c
                    spanStart = i
                }
            } else if (c in closer) {
                open = c
                spanStart = i
            }
        }
        return spans
    }

    private fun Char.isAscii() = code < 128

    private fun isAsciiLetter(c: Char) = c in 'a'..'z' || c in 'A'..'Z'

    private fun isAsciiWord(c: Char) = isAsciiLetter(c) || c in '0'..'9' || c == '_'

    /** A letter, number or `_`; a surrogate half never is one. */
    private fun isWordCharacter(c: Char) = c == '_' || (!c.isSurrogate() && c.isLetterOrDigit())
}
