package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.dictation.DictationIcons
import com.frederikberg.pai.sessions.SessionDot
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.start.PaiMark
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.theme.PaiPalette
import com.frederikberg.pai.usage.HOURGLASS

private const val STATE_PREFIX = "state:"
private const val APP_PREFIX = "app:"

/** The icon this app draws for each symbol name of the help words, the one the thing has on its own screen. */
private fun icon(name: String): ImageVector? =
    when (name) {
        "new-session", "attach" -> Icons.Filled.Add
        "send" -> Icons.AutoMirrored.Filled.Send
        "microphone" -> DictationIcons.Mic
        "listen" -> Icons.Filled.PlayArrow
        "bell" -> Icons.Filled.Notifications
        "settings" -> Icons.Filled.Settings
        "feedback" -> Icons.Filled.FavoriteBorder
        "lock" -> Icons.Filled.Lock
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
        name == "guest-usage" -> Text(HOURGLASS, style = MaterialTheme.typography.titleMedium)
        name == "plan-alert" -> Text("⚠", color = PaiPalette.red500, style = MaterialTheme.typography.titleMedium)
        else -> icon(name)?.let { Icon(it, contentDescription = null, Modifier.size(size)) }
    }
}
