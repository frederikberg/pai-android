package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.dictation.PastRecordingsRoute
import com.frederikberg.pai.kit.session.Connection

/** The recordings made in a session, or in all of them. */
fun NavGraphBuilder.sessionToolsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.PastRecordings> { entry ->
        PastRecordingsRoute(graph, connection, nav, entry.toRoute<Route.PastRecordings>().sessionId)
    }
}
