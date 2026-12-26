package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.openitems.OpenItemsRoute
import com.frederikberg.pai.reports.ReportRoute
import com.frederikberg.pai.reports.ReportsRoute

/** The Reports app: the list and one report. */
fun NavGraphBuilder.reportsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.Reports>(AppRegistry.REPORTS) { entry ->
        when (entry.toRoute<Route.Reports>().tab) {
            Route.Reports.OPEN_ITEMS -> OpenItemsRoute(graph, connection, nav)
            else -> ReportsRoute(graph, connection, nav)
        }
    }
    composable<Route.Report> { entry -> ReportRoute(graph, connection, entry.toRoute<Route.Report>().id, nav) }
}
