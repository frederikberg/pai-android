package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.notifications.NotificationsRoute

/** The notification centre. */
fun NavGraphBuilder.notificationsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.Notifications>(AppRegistry.NOTIFICATIONS) { entry ->
        NotificationsRoute(graph, connection, entry.toRoute<Route.Notifications>().notificationId, nav)
    }
}
