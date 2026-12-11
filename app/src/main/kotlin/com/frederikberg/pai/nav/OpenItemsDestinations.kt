package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.openitems.OpenItemsRoute
import com.frederikberg.pai.subagents.SubagentListRoute

/** Open items, and the subagents a session started. */
fun NavGraphBuilder.openItemsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.OpenItems> { OpenItemsRoute(graph, connection, nav) }
    composable<Route.Subagents> { entry ->
        SubagentListRoute(graph, connection, entry.toRoute<Route.Subagents>().parentId, nav)
    }
}
