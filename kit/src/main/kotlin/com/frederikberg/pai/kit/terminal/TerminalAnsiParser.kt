package com.frederikberg.pai.kit.terminal

/**
 * Turns one folded pane capture (see [TerminalFrameFolder]) into a [TerminalScreen].
 *
 * `tmux capture-pane -e` resolves the grid to its final visual state before emitting, so there is no
 * cursor addressing left to replay. It can still emit non-colour CSI (cursor moves it did not
 * collapse, erase-in-line) and, from whatever ran in the pane, OSC sequences such as a hyperlink;
 * both are recognised and dropped instead of drawn. A sequence cut off by the end of the capture is
 * kept as literal text: losing characters is worse than losing a colour.
 */
object TerminalAnsiParser {
    private const val ESC = '\u001B'
    private const val BEL = '\u0007'

    fun parse(text: String): TerminalScreen {
        val lines = mutableListOf<TerminalLine>()
        var runs = mutableListOf<TerminalRun>()
        val buffer = StringBuilder()
        var style = TerminalStyle()

        fun flushRun() {
            if (buffer.isEmpty()) return
            runs += TerminalRun(buffer.toString(), style)
            buffer.setLength(0)
        }

        fun flushLine() {
            flushRun()
            lines += TerminalLine(runs)
            runs = mutableListOf()
        }

        var i = 0
        while (i < text.length) {
            val char = text[i]
            when {
                char == '\n' -> {
                    flushLine()
                    i++
                }
                // The pane separates rows with a bare newline; a carriage return carries no meaning this layer honours.
                char == '\r' -> i++
                char == ESC -> {
                    when (text.getOrNull(i + 1)) {
                        '[' -> {
                            val csi = parseCsi(text, i + 2)
                            if (csi == null) {
                                buffer.append(char)
                                i++
                            } else {
                                if (csi.finalByte == 'm') {
                                    val updated = applySgr(csi.params, style)
                                    if (updated != style) {
                                        flushRun()
                                        style = updated
                                    }
                                }
                                // Any other final byte is a recognised CSI that is not colour: dropped, not drawn.
                                i = csi.end
                            }
                        }
                        ']' -> {
                            val end = consumeOsc(text, i + 2)
                            if (end == null) {
                                buffer.append(char)
                                i++
                            } else {
                                i = end
                            }
                        }
                        // A lone ESC or an introducer not recognised stays as text and never swallows what follows it.
                        else -> {
                            buffer.append(char)
                            i++
                        }
                    }
                }
                else -> {
                    buffer.append(char)
                    i++
                }
            }
        }
        flushLine()
        return TerminalScreen(lines)
    }

    private class Csi(
        val finalByte: Char,
        val params: List<Int>,
        val end: Int,
    )

    /**
     * [from] is the index right after `ESC [`. ECMA-48: parameter bytes (0x30-0x3F), intermediate bytes
     * (0x20-0x2F), then one final byte (0x40-0x7E). Null when the capture ends before a final byte.
     */
    private fun parseCsi(
        text: String,
        from: Int,
    ): Csi? {
        var cursor = from
        while (cursor < text.length && text[cursor].code in 0x30..0x3F) cursor++
        val paramsEnd = cursor
        while (cursor < text.length && text[cursor].code in 0x20..0x2F) cursor++
        if (cursor >= text.length || text[cursor].code !in 0x40..0x7E) return null
        // A private-mode marker or a ':' sub-parameter separator can sit among the digits; stripping them
        // keeps a code this parser does not special-case a number instead of failing the sequence.
        val params =
            text.substring(from, paramsEnd).split(';').map { group ->
                group.filter { it in '0'..'9' }.toIntOrNull() ?: 0
            }
        return Csi(text[cursor], params, cursor + 1)
    }

    /** Applies the codes in order to a copy of [style]; a code not recognised leaves everything as it was. */
    private fun applySgr(
        params: List<Int>,
        style: TerminalStyle,
    ): TerminalStyle {
        var result = style
        var index = 0
        while (index < params.size) {
            val code = params[index]
            when (code) {
                0 -> result = TerminalStyle()
                1 -> result = result.copy(bold = true)
                2 -> result = result.copy(dim = true)
                3 -> result = result.copy(italic = true)
                4 -> result = result.copy(underline = true)
                22 -> result = result.copy(bold = false, dim = false)
                23 -> result = result.copy(italic = false)
                24 -> result = result.copy(underline = false)
                in 30..37 -> result = result.copy(foreground = TerminalColor.Standard(code - 30))
                39 -> result = result.copy(foreground = null)
                in 40..47 -> result = result.copy(background = TerminalColor.Standard(code - 40))
                49 -> result = result.copy(background = null)
                in 90..97 -> result = result.copy(foreground = TerminalColor.Standard(code - 90 + 8))
                in 100..107 -> result = result.copy(background = TerminalColor.Standard(code - 100 + 8))
                38, 48 -> {
                    val extended = extendedColor(params, index)
                    if (extended.color != null) {
                        result =
                            if (code == 38) {
                                result.copy(foreground = extended.color)
                            } else {
                                result.copy(background = extended.color)
                            }
                    }
                    index = extended.next
                    continue
                }
            }
            index++
        }
        return result
    }

    private class Extended(
        val color: TerminalColor?,
        val next: Int,
    )

    /**
     * `params[at]` is the 38 or 48 itself. Reads the `5;n` or `2;r;g;b` form after it. A form cut short
     * by the end of the list consumes only its selector, so parsing resumes at whatever follows instead
     * of reading it as colour components.
     */
    private fun extendedColor(
        params: List<Int>,
        at: Int,
    ): Extended {
        if (at + 1 >= params.size) return Extended(null, at + 1)
        return when {
            params[at + 1] == 5 && at + 2 < params.size ->
                Extended(TerminalColor.Indexed(params[at + 2].coerceIn(0, 255)), at + 3)
            params[at + 1] == 2 && at + 4 < params.size ->
                Extended(
                    TerminalColor.TrueColor(
                        params[at + 2].coerceIn(0, 255),
                        params[at + 3].coerceIn(0, 255),
                        params[at + 4].coerceIn(0, 255),
                    ),
                    at + 5,
                )
            else -> Extended(null, at + 2)
        }
    }

    /** [from] is the index right after `ESC ]`. Ends at BEL or `ESC \`; null when neither comes before the capture ends. */
    private fun consumeOsc(
        text: String,
        from: Int,
    ): Int? {
        var cursor = from
        while (cursor < text.length) {
            if (text[cursor] == BEL) return cursor + 1
            if (text[cursor] == ESC && text.getOrNull(cursor + 1) == '\\') return cursor + 2
            cursor++
        }
        return null
    }
}
