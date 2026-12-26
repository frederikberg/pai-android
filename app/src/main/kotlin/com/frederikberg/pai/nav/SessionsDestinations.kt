package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.sessions.SessionDetailsRoute
import com.frederikberg.pai.sessions.SessionsRoute

/** The session list, and what there is to know about one session. */
fun NavGraphBuilder.sessionsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.Sessions>(AppRegistry.SESSIONS) { SessionsRoute(graph, connection, nav) }
    composable<Route.SessionDetails> { entry ->
        SessionDetailsRoute(graph, connection, entry.toRoute<Route.SessionDetails>().id, nav)
    }
}
