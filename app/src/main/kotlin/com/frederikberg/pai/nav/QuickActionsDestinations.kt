package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.quickactions.QuickActionsRoute

/** The Quick Actions app. */
fun NavGraphBuilder.quickActionsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.QuickActions>(AppRegistry.QUICK_ACTIONS) { entry ->
        QuickActionsRoute(graph, connection, nav, entry.toRoute<Route.QuickActions>().camera)
    }
}
