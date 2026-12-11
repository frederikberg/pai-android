package com.frederikberg.pai.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.UsagePaceLevel

/**
 * The colours of the server's web app (`web/src/index.css`, its `@theme` block, and the Tailwind
 * colours it uses for states), the same ones the iPhone app mirrors. Screens use [PaiRoles], never
 * these directly.
 */
object PaiPalette {
    val primary500 = Color(0xFF3B82F6)
    val primary600 = Color(0xFF2563EB)
    val surface400 = Color(0xFF94A3B8)
    val surface500 = Color(0xFF64748B)

    /** A message another session relayed in, drawn on the same bubble as one the person typed. */
    val relay500 = Color(0xFF10B981)
    val relay600 = Color(0xFF059669)

    /** Marks the agent's own prose among the tool rows. */
    val assistant400 = Color(0xFFA78BFA)
    val assistant500 = Color(0xFF8B5CF6)

    /** The ring around the message a link landed on. */
    val deeplinkRing = Color(0xFFFACC15)

    val blue400 = Color(0xFF60A5FA)
    val green500 = Color(0xFF22C55E)
    val green600 = Color(0xFF16A34A)
    val yellow400 = Color(0xFFFACC15)
    val yellow500 = Color(0xFFEAB308)
    val yellow600 = Color(0xFFCA8A04)
    val amber500 = Color(0xFFF59E0B)
    val orange500 = Color(0xFFF97316)
    val red400 = Color(0xFFF87171)
    val red500 = Color(0xFFEF4444)
    val red600 = Color(0xFFDC2626)
}

/** What a colour means on a screen; the one place a block asks for one. */
@Immutable
data class PaiRoles(
    val dotWorking: Color,
    val dotDone: Color,
    val dotBlocked: Color,
    val dotError: Color,
    val dotClosed: Color,
    /** The person's own message bubble. */
    val ownBubble: Color,
    val relayBubble: Color,
    val assistantMark: Color,
    val deeplinkRing: Color,
    val warn: Color,
    val error: Color,
    /** A usage bar's fill by its pace level. */
    val paceOnPace: Color,
    val paceSlightlyOver: Color,
    val paceOver: Color,
    val paceFarOver: Color,
    /** The same levels as text, which needs more contrast than a fill. */
    val paceTextOnPace: Color,
    val paceTextSlightlyOver: Color,
    val paceTextOver: Color,
    val paceTextFarOver: Color,
) {
    /** The dot of a session by what the server says it shows; an unknown state is drawn as closed. */
    fun dot(state: DisplayState?): Color =
        when (state) {
            DisplayState.Starting, DisplayState.Working -> dotWorking
            DisplayState.Done -> dotDone
            DisplayState.Blocked -> dotBlocked
            DisplayState.Error -> dotError
            else -> dotClosed
        }

    fun paceFill(level: UsagePaceLevel?): Color =
        when (level) {
            UsagePaceLevel.SlightlyOver -> paceSlightlyOver
            UsagePaceLevel.Over -> paceOver
            UsagePaceLevel.FarOver -> paceFarOver
            else -> paceOnPace
        }

    fun paceText(level: UsagePaceLevel?): Color =
        when (level) {
            UsagePaceLevel.SlightlyOver -> paceTextSlightlyOver
            UsagePaceLevel.Over -> paceTextOver
            UsagePaceLevel.FarOver -> paceTextFarOver
            else -> paceTextOnPace
        }

    companion object {
        val Light =
            PaiRoles(
                dotWorking = PaiPalette.blue400,
                dotDone = PaiPalette.green500,
                dotBlocked = PaiPalette.amber500,
                dotError = PaiPalette.red500,
                dotClosed = PaiPalette.surface400,
                ownBubble = PaiPalette.primary600,
                relayBubble = PaiPalette.relay600,
                assistantMark = PaiPalette.assistant500,
                deeplinkRing = PaiPalette.deeplinkRing,
                warn = PaiPalette.amber500,
                error = PaiPalette.red600,
                paceOnPace = PaiPalette.green500,
                paceSlightlyOver = PaiPalette.yellow500,
                paceOver = PaiPalette.orange500,
                paceFarOver = PaiPalette.red500,
                paceTextOnPace = PaiPalette.green600,
                paceTextSlightlyOver = PaiPalette.yellow600,
                paceTextOver = PaiPalette.orange500,
                paceTextFarOver = PaiPalette.red500,
            )

        val Dark =
            Light.copy(
                ownBubble = PaiPalette.primary500,
                relayBubble = PaiPalette.relay500,
                assistantMark = PaiPalette.assistant400,
                error = PaiPalette.red400,
                paceTextOnPace = PaiPalette.green500,
                paceTextSlightlyOver = PaiPalette.yellow400,
                paceTextFarOver = PaiPalette.red400,
            )
    }
}

val LocalPaiRoles = staticCompositionLocalOf { PaiRoles.Light }

/** The roles of the theme in use. */
object PaiColors {
    val roles: PaiRoles
        @Composable
        @ReadOnlyComposable
        get() = LocalPaiRoles.current
}
