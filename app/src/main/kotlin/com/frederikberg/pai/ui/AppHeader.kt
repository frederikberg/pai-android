package com.frederikberg.pai.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.notifications.NotificationsBell
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.ServiceNotice

object AppHeaderTags {
    const val APPS = "header-apps"
}

/**
 * What the shared parts of a screen need from the app around them: the count on the bell, what the whole app has to
 * say, and where the shared buttons lead. Provided once above the navigation; a screen only chooses what it puts
 * before and after the buttons.
 */
@Immutable
data class AppHeaderControls(
    val unread: Int,
    /** Opens the sheet of all apps. */
    val onApps: () -> Unit,
    val onNotifications: () -> Unit,
    /** Opens "Report a problem", about the session given when there is one. */
    val onReportProblem: (sessionId: String?) -> Unit = {},
    /** A report the person sent is still on this phone. */
    val reportWaiting: Boolean = false,
    /** Drawn under the bar of every first screen but Home, which has a card for it. */
    val serviceNotice: ServiceNotice? = null,
    /** Whether the navigation bar is on this screen: it then needs no way back and no Apps button of its own. */
    val navigationBar: Boolean = false,
)

/** Null where no navigation surrounds the screen (a test of one screen), and the shared buttons are then left out. */
val LocalAppHeader = staticCompositionLocalOf<AppHeaderControls?> { null }

/**
 * The buttons in the bar of every app's first screen, left to right: what the app puts [before] (two buttons of its
 * own at most, its search and its filters), the Apps button where the navigation bar is not on screen, the
 * Notifications bell, then [after], which holds the "more" menu and nothing else, so that it is always last. The order
 * is declared here and nowhere else; what does not fit in two buttons goes into the menu. The Notifications app passes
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
        if (!controls.navigationBar) AppsButton()
        if (withBell) NotificationsBell(controls.unread, controls.onNotifications)
    }
    after()
}

/** Opens the sheet of all apps over the screen the person is on; nothing where no navigation surrounds it. */
@Composable
fun AppsButton(modifier: Modifier = Modifier) {
    val controls = LocalAppHeader.current ?: return
    PaiIconButton(
        PaiIcons.apps,
        stringResource(R.string.header_apps),
        controls.onApps,
        modifier.testTag(AppHeaderTags.APPS),
    )
}
