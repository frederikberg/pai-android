package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.newsession.NewSessionRoute

/** Starting a new session. */
fun NavGraphBuilder.composeDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    // Built with the signed-in navigation rather than on the first composer: what an earlier process
    // left queued goes out at once, not only once a composer is opened.
    graph.composerHub(connection)
    composable<Route.NewSession> { NewSessionRoute(graph, connection, nav) }
}
