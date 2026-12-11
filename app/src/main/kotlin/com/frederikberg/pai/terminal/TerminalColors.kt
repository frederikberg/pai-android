package com.frederikberg.pai.terminal

import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.kit.terminal.TerminalColor

/**
 * The pane's colours: the web terminal's own chrome (dark slate, or white) and xterm.js's default 16-slot
 * palette, so the same escape codes read the same here as on the web.
 */
object TerminalColors {
    val darkBackground = Color(0xFF0F172A)
    val darkForeground = Color(0xFFE2E8F0)
    val lightBackground = Color(0xFFFFFFFF)
    val lightForeground = Color(0xFF1E293B)

    private val standard =
        listOf(
            0x2E3436,
            0xCC0000,
            0x4E9A06,
            0xC4A000,
            0x3465A4,
            0x75507B,
            0x06989A,
            0xD3D7CF,
            0x555753,
            0xEF2929,
            0x8AE234,
            0xFCE94F,
            0x729FCF,
            0xAD7FA8,
            0x34E2E2,
            0xEEEEEC,
        ).map { Color(0xFF000000 or it.toLong()) }

    private val cubeSteps = intArrayOf(0x00, 0x5F, 0x87, 0xAF, 0xD7, 0xFF)

    fun resolve(color: TerminalColor): Color =
        when (color) {
            is TerminalColor.Standard -> standard.getOrElse(color.index) { standard[0] }
            is TerminalColor.Indexed -> indexed(color.index)
            is TerminalColor.TrueColor -> Color(color.red, color.green, color.blue)
        }

    /** 0-15 are the standard slots, 16-231 a 6x6x6 cube, 232-255 a 24-step grey ramp. */
    private fun indexed(index: Int): Color {
        if (index < 16) return standard.getOrElse(index) { standard[0] }
        if (index >= 232) {
            val level = 8 + (index - 232) * 10
            return Color(level, level, level)
        }
        val cube = index - 16
        return Color(cubeSteps[cube / 36 % 6], cubeSteps[cube / 6 % 6], cubeSteps[cube % 6])
    }
}
