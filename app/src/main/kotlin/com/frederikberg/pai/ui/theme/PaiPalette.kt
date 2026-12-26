package com.frederikberg.pai.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.UsagePaceLevel

/** Colours that hold in both modes, for a surface that has no mode of its own (the terminal). Screens use [PaiTokens]. */
object PaiPalette {
    val blue400 = Color(0xFF60A5FA)
    val surface400 = Color(0xFF94A3B8)
    val surface500 = Color(0xFF64748B)
    val green500 = Color(0xFF22C55E)
    val yellow500 = Color(0xFFEAB308)
    val amber500 = Color(0xFFF59E0B)
    val orange500 = Color(0xFFF97316)
    val red500 = Color(0xFFEF4444)
}

/** What a colour means on a screen, read from the [tokens] of the mode in use. */
@Immutable
data class PaiRoles(
    private val tokens: PaiTokens,
) {
    val dotStarting: Color get() = PaiPalette.blue400
    val dotWorking: Color get() = tokens.green.solid
    val dotDone: Color get() = tokens.green.solid
    val dotBlocked: Color get() = tokens.amber.solid
    val dotError: Color get() = tokens.red.solid
    val dotClosed: Color get() = tokens.outline

    /** The person's own message bubble. */
    val ownBubble: Color get() = tokens.accent
    val relayBubble: Color get() = tokens.green.text
    val assistantMark: Color get() = tokens.assistant

    /** The ring around the message a link landed on. */
    val deeplinkRing: Color get() = tokens.amber.solid
    val warn: Color get() = tokens.amber.text
    val error: Color get() = tokens.red.text

    val paceSlightlyOver: Color get() = tokens.amber.solid
    val paceOver: Color get() = tokens.red.solid

    /** The dot of a session by what the server says it shows; an unknown state is drawn as closed. */
    fun dot(state: DisplayState?): Color =
        when (state) {
            DisplayState.Starting -> dotStarting
            DisplayState.Working -> dotWorking
            DisplayState.Done -> dotDone
            DisplayState.Blocked -> dotBlocked
            DisplayState.Error -> dotError
            else -> dotClosed
        }

    /** A usage bar's fill by its pace level. */
    fun paceFill(level: UsagePaceLevel?): Color = pace(level).solid

    /** The same levels as text, which needs more contrast than a fill. */
    fun paceText(level: UsagePaceLevel?): Color = pace(level).text

    private fun pace(level: UsagePaceLevel?): PaiHueColors =
        when (level) {
            UsagePaceLevel.SlightlyOver -> tokens.amber
            UsagePaceLevel.Over, UsagePaceLevel.FarOver -> tokens.red
            else -> tokens.green
        }
}

val LocalPaiTokens = staticCompositionLocalOf { PaiTokens.Light }

/** The colours of the theme in use. */
object PaiColors {
    val current: PaiTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalPaiTokens.current

    val roles: PaiRoles
        @Composable
        @ReadOnlyComposable
        get() = PaiRoles(LocalPaiTokens.current)
}
