package com.frederikberg.pai.start

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.ui.kit.CountBadge
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiTone
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.color
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/** One app with what it says right now. */
@Immutable
data class AppOnHome(
    val tile: AppTile,
    val status: StatusLine? = null,
)

/** The first apps, large: the icon, the name under it, and up to two lines of what goes on. */
@Composable
internal fun LargeTiles(
    apps: List<AppOnHome>,
    onOpen: (AppTile) -> Unit,
) = TileGrid(apps) { app, modifier ->
    Column(
        modifier.tile(app, onOpen).heightIn(min = 132.dp).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        IconSquare(app.tile.filledIcon, app.tile.hue)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                stringResource(app.tile.label),
                style = PaiType.row.copy(fontWeight = FontWeight.SemiBold),
                color = PaiColors.current.on,
            )
            app.status?.let { Text(it.text(), style = PaiType.body2, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The other apps, small: the icon beside the name. */
@Composable
internal fun SmallTiles(
    apps: List<AppOnHome>,
    onOpen: (AppTile) -> Unit,
    tone: PaiTone = PaiTone.Card,
) = TileGrid(apps) { app, modifier ->
    Row(
        modifier.tile(app, onOpen, tone).heightIn(min = 68.dp).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconSquare(app.tile.filledIcon, app.tile.hue)
        Column(Modifier.weight(1f)) {
            Text(stringResource(app.tile.label), style = PaiType.row, color = PaiColors.current.on)
            app.status?.let { Text(it.text(), style = PaiType.meta, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** Every app as one list: what large text gets instead of tiles. */
@Composable
internal fun AppRows(
    apps: List<AppOnHome>,
    onOpen: (AppTile) -> Unit,
) {
    PaiGroup {
        apps.forEach { app ->
            PaiRow(
                title = AnnotatedString(stringResource(app.tile.label)),
                second = app.status?.text(),
                leading = { IconSquare(app.tile.filledIcon, app.tile.hue) },
                titleStyle = PaiType.row.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.testTag(StartTags.tile(app.tile.id)),
                onClick = { onOpen(app.tile) },
            )
        }
    }
}

@Composable
private fun Modifier.tile(
    app: AppOnHome,
    onOpen: (AppTile) -> Unit,
    tone: PaiTone = PaiTone.Card,
): Modifier =
    clip(PaiShapes.tile)
        .background(tone.color())
        .clickable(role = Role.Button) { onOpen(app.tile) }
        .testTag(StartTags.tile(app.tile.id))

/** Two tiles to a row, both as high as the higher one. */
@Composable
private fun TileGrid(
    apps: List<AppOnHome>,
    tile: @Composable (AppOnHome, Modifier) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        apps.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                row.forEach { tile(it, Modifier.weight(1f).fillMaxHeight()) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

object AppsSheetTags {
    const val HOME = "apps-sheet-home"
    const val NOTIFICATIONS = "apps-sheet-notifications"
}

/** Every app, opened over the screen the person is on; what they choose opens above it, so Back returns here. */
@Composable
fun AppsSheet(
    apps: List<AppOnHome>,
    unread: Int,
    onOpen: (AppTile) -> Unit,
    onHome: () -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(onDismiss, title = stringResource(R.string.start_go_to)) { sheet ->
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val others = apps.filter { it.tile.route !is Route.Notifications }
            val notifications = (apps - others.toSet()).firstOrNull()?.tile
            PaiGroup {
                PaiRow(
                    title = stringResource(R.string.app_home),
                    leading = { IconSquare(PaiIcons.homeFill, PaiHue.Grey, size = 32.dp) },
                    opens = RowOpens.Place,
                    modifier = Modifier.testTag(AppsSheetTags.HOME),
                    onClick = { sheet.close(onHome) },
                )
                if (notifications != null) {
                    PaiRow(
                        title = stringResource(notifications.label),
                        leading = { IconSquare(notifications.filledIcon, notifications.hue, size = 32.dp) },
                        trailing = { if (unread > 0) CountBadge(unread) },
                        opens = RowOpens.Place,
                        modifier = Modifier.testTag(AppsSheetTags.NOTIFICATIONS),
                        onClick = { sheet.close { onOpen(notifications) } },
                    )
                }
            }
            val open: (AppTile) -> Unit = { tile -> sheet.close { onOpen(tile) } }
            if (isLargeText()) AppRows(others, open) else SmallTiles(others, open, PaiTone.Field)
        }
    }
}
