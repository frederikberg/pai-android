package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.sessions.SessionDot
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.start.PaiMark
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.usage.HOURGLASS

private const val STATE_PREFIX = "state:"
private const val APP_PREFIX = "app:"

/** The icon this app draws for each symbol name of the help words, the one the thing has on its own screen. */
private fun icon(name: String): Int? =
    when (name) {
        "new-session", "attach" -> PaiIcons.add
        "send" -> PaiIcons.send
        "microphone" -> PaiIcons.mic
        "listen" -> PaiIcons.playArrow
        "bell" -> PaiIcons.notifications
        "settings" -> PaiIcons.settings
        "feedback" -> PaiIcons.feedback
        "lock" -> PaiIcons.lock
        "pin" -> PaiIcons.keep
        "folder" -> PaiIcons.folder
        else -> null
    }

/**
 * The glyph beside a help entry or on a guide card. A name this app does not know draws nothing, so
 * the server can name a symbol before every client has one.
 */
@Composable
fun HelpSymbol(
    name: String?,
    size: Dp = 20.dp,
) {
    if (name == null) return
    when {
        name.startsWith(STATE_PREFIX) -> SessionDot(DisplayState(name.removePrefix(STATE_PREFIX)), Modifier.size(10.dp))
        name.startsWith(APP_PREFIX) ->
            AppTile.of(name.removePrefix(APP_PREFIX))?.let { IconSquare(it.filledIcon, it.hue, size = size + 12.dp) }
        name == "apps" -> PaiIcon(PaiIcons.apps, null, size = size)
        name == "welcome" ->
            PaiMark(size = size + 12.dp)
        name == "guest-usage" -> Text(HOURGLASS, style = PaiType.row)
        name == "plan-alert" -> PaiIcon(PaiIcons.warningFill, null, tint = PaiColors.current.red.text, size = size)
        else -> icon(name)?.let { PaiIcon(it, null, size = size) }
    }
}
