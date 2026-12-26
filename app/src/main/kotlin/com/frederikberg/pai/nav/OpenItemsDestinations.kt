package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.subagents.SubagentListRoute

/** The subagents a session started; the open items are a tab of the Reports app. */
fun NavGraphBuilder.openItemsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Subagents> { entry ->
        SubagentListRoute(graph, connection, entry.toRoute<Route.Subagents>().parentId, nav)
    }
}
