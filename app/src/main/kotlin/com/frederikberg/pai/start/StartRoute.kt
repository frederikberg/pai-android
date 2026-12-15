package com.frederikberg.pai.start

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.notifications.unreadNotifications
import com.frederikberg.pai.settings.appOrder

/** The start screen wired to the connection: the apps this person may open, in their order. */
@Composable
fun StartRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    val capabilities by connection.me.capabilities.collectAsState()
    val order by graph.appOrder(connection).collectAsState()
    val reachability by connection.reachability.collectAsState()
    val tiles =
        AppOrder
            .arrange(order, AppRegistry.listed(capabilities))
            .all
            .mapNotNull { AppTile.of(it.id) }
    val unread by graph.unreadNotifications(connection).collectAsState()
    StartScreen(
        state = StartUiState(tiles, OfflineNotice.make(reachability), unread),
        onOpen = { nav.open(it.route) },
        onSettings = { nav.open(Route.Settings) },
        onNotifications = { nav.open(Route.Notifications()) },
    )
}
