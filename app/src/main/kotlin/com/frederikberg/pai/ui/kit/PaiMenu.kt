package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/** The entries of a menu; each closes the menu before it acts. */
class PaiMenuScope internal constructor(
    private val close: () -> Unit,
) {
    @Composable
    fun Item(
        text: String,
        icon: Int,
        modifier: Modifier = Modifier,
        danger: Boolean = false,
        enabled: Boolean = true,
        onClick: () -> Unit,
    ) = Entry(text, icon, modifier, if (danger) PaiColors.current.red.text else null, null, enabled, onClick)

    /** Sets the rare entries, or what takes something away, apart from those used often. */
    @Composable
    fun Divider() = HorizontalDivider(Modifier.padding(vertical = 4.dp), color = PaiColors.current.hairline)

    /** "Report a problem": the last entry of an app's own menu. */
    @Composable
    fun ReportProblem(sessionId: String? = null) {
        val header = LocalAppHeader.current ?: return
        val drawn = Sign.ReportProblem.hue.drawn(PaiColors.current)
        Entry(
            stringResource(R.string.kit_report_problem),
            Sign.ReportProblem.filled,
            Modifier,
            null,
            drawn.text,
            true,
        ) {
            header.onReportProblem(sessionId)
        }
    }

    @Composable
    private fun Entry(
        text: String,
        icon: Int,
        modifier: Modifier,
        ink: Color?,
        iconInk: Color?,
        enabled: Boolean,
        onClick: () -> Unit,
    ) {
        val colors = PaiColors.current
        val words = if (enabled) ink ?: colors.on else colors.on3
        DropdownMenuItem(
            text = { Text(text, style = PaiType.row, color = words) },
            leadingIcon = { PaiIcon(icon, null, tint = iconInk ?: ink ?: colors.on2) },
            enabled = enabled,
            modifier = modifier,
            onClick = {
                close()
                onClick()
            },
        )
    }
}

/** A menu that opens at whatever box it is placed in. */
@Composable
fun PaiMenu(
    open: Boolean,
    onClose: () -> Unit,
    items: @Composable PaiMenuScope.() -> Unit,
) {
    DropdownMenu(
        expanded = open,
        onDismissRequest = onClose,
        offset = DpOffset(4.dp, 0.dp),
        shape = PaiShapes.card,
        containerColor = PaiColors.current.card,
        tonalElevation = 0.dp,
        modifier = Modifier.widthIn(min = 200.dp).padding(vertical = 2.dp),
    ) { PaiMenuScope(onClose).items() }
}

/** The three dots of a bar or a card with their menu. */
@Composable
fun MoreButton(
    modifier: Modifier = Modifier,
    items: @Composable PaiMenuScope.() -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        PaiIconButton(PaiIcons.moreVert, stringResource(R.string.kit_more), { open = true }, modifier)
        PaiMenu(open, { open = false }, items)
    }
}

/** Gives [content] a menu that opens at it: `PressMenu({ Item(…) }) { open -> PaiRow(…, onLongClick = open) }`. */
@Composable
fun PressMenu(
    items: @Composable PaiMenuScope.() -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (open: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        content { open = true }
        PaiMenu(open, { open = false }, items)
    }
}
