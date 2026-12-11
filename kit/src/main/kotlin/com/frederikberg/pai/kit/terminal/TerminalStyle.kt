package com.frederikberg.pai.kit.terminal

/**
 * A terminal colour as SGR states it, never resolved to RGB here: the 16-slot palette is a theme
 * choice the view makes.
 */
sealed interface TerminalColor {
    /** SGR 30-37 / 90-97 (foreground) and 40-47 / 100-107 (background) as one palette index: 0-7 normal, 8-15 bright. */
    data class Standard(
        val index: Int,
    ) : TerminalColor

    /** SGR `38;5;n` / `48;5;n`, the 256-colour palette. */
    data class Indexed(
        val index: Int,
    ) : TerminalColor

    /** SGR `38;2;r;g;b` / `48;2;r;g;b`, 24-bit colour. */
    data class TrueColor(
        val red: Int,
        val green: Int,
        val blue: Int,
    ) : TerminalColor
}

/** The SGR attributes in force at a point of the capture. They carry across a line break: tmux only repeats a code where an attribute changes. */
data class TerminalStyle(
    val foreground: TerminalColor? = null,
    val background: TerminalColor? = null,
    val bold: Boolean = false,
    val dim: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
)
