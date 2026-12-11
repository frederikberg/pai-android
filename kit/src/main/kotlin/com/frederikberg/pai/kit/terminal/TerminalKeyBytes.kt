package com.frederikberg.pai.kit.terminal

enum class TerminalArrow { Up, Down, Left, Right }

/** The raw VT100 sequences the key bar sends through `terminal/input`; the route takes bytes as they are. */
object TerminalKeyBytes {
    fun arrow(direction: TerminalArrow): String =
        when (direction) {
            TerminalArrow.Up -> "\u001B[A"
            TerminalArrow.Down -> "\u001B[B"
            TerminalArrow.Right -> "\u001B[C"
            TerminalArrow.Left -> "\u001B[D"
        }

    const val ESCAPE = "\u001B"

    /**
     * Enter. The same byte means "submit" or "line break" depending on whether it arrives alone or with
     * typed text in one write, which is why the draft is held locally and leaves in one request with this
     * appended: sent plainly the server types the text and then presses a real Enter; sent literally the
     * whole payload is one write and the prompt takes it as a line break.
     */
    const val SUBMIT = "\r"

    /** Control-A to Control-Z (`letter - 64`); null for anything else. Case does not matter. */
    fun controlChord(letter: Char): String? {
        val upper = letter.uppercaseChar()
        return if (upper in 'A'..'Z') (upper.code - 64).toChar().toString() else null
    }
}
