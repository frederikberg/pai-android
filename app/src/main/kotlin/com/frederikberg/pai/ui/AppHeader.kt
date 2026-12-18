package com.frederikberg.pai.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.notifications.NotificationsBell

object AppHeaderTags {
    const val APPS = "header-apps"
}

/**
 * What the header buttons every app shares need from the app around them: the count on the bell and
 * where the two buttons lead. Provided once above the navigation; a screen only chooses what it puts
 * before and after them.
 */
class AppHeaderControls(
    val unread: Int,
    val onApps: () -> Unit,
    val onNotifications: () -> Unit,
)

/** Null where no navigation surrounds the screen (a test of one screen), and the shared buttons are then left out. */
val LocalAppHeader = staticCompositionLocalOf<AppHeaderControls?> { null }

/**
 * The buttons in the top bar of every app's first screen, left to right: what the app puts [before]
 * (its plus), the Apps button, the Notifications bell, then what it puts [after] (its search, settings
 * or menu). The order is declared here and nowhere else. The Notifications app passes
 * [withBell] = false: its bell would open the page the person is on.
 */
@Composable
fun RowScope.AppHeaderActions(
    withBell: Boolean = true,
    before: @Composable RowScope.() -> Unit = {},
    after: @Composable RowScope.() -> Unit = {},
) {
    val controls = LocalAppHeader.current
    before()
    if (controls != null) {
        IconButton(onClick = controls.onApps, modifier = Modifier.testTag(AppHeaderTags.APPS)) {
            Icon(AppsGrid, contentDescription = stringResource(R.string.header_apps))
        }
        if (withBell) NotificationsBell(controls.unread, controls.onNotifications)
    }
    after()
}

/** Four squares, the usual picture of an app list; the core icon set has none. */
internal val AppsGrid: ImageVector =
    ImageVector
        .Builder("AppsGrid", 24.dp, 24.dp, 24f, 24f)
        .path(fill = SolidColor(Color.Black)) {
            square(4f, 4f)
            square(14f, 4f)
            square(4f, 14f)
            square(14f, 14f)
        }.build()

private fun androidx.compose.ui.graphics.vector.PathBuilder.square(
    x: Float,
    y: Float,
) {
    moveTo(x, y)
    horizontalLineToRelative(6f)
    verticalLineToRelative(6f)
    horizontalLineToRelative(-6f)
    close()
}
