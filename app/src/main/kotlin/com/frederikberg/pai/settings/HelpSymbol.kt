package com.frederikberg.pai.settings

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.sessions.StateSign
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.Sign

private const val STATE_PREFIX = "state:"
private const val APP_PREFIX = "app:"

/**
 * The glyph beside a help entry or on a guide card, the one the thing has on its own screen. A name this app has no
 * sign for draws nothing, so the server can name a symbol before every client has one.
 */
@Composable
fun HelpSymbol(
    name: String?,
    size: Dp = 20.dp,
) {
    if (name == null) return
    val app = if (name.startsWith(APP_PREFIX)) AppTile.of(name.removePrefix(APP_PREFIX)) else null
    val sign = Sign.of(name)
    when {
        name.startsWith(STATE_PREFIX) -> StateSign(DisplayState(name.removePrefix(STATE_PREFIX)), size = 10.dp)
        app != null -> IconSquare(app.filledIcon, app.hue, size = size + 12.dp)
        sign != null ->
            PaiIcon(
                sign.icon,
                null,
                tint = if (sign.hue.paiHue == null) LocalContentColor.current else sign.tint,
                size = size,
            )
    }
}
