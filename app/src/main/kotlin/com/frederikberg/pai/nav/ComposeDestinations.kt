package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.composer.NoteRoute
import com.frederikberg.pai.composer.PastMessagesRoute
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.newsession.NewSessionRoute

/** Starting a new session, and what the message box brings back. */
fun NavGraphBuilder.composeDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    // Built with the signed-in navigation rather than on the first composer: what an earlier process
    // left queued goes out at once, not only once a composer is opened.
    graph.composerHub(connection)
    composable<Route.NewSession> { entry -> NewSessionRoute(graph, connection, nav, entry.toRoute<Route.NewSession>()) }
    composable<Route.PastMessages> { entry ->
        PastMessagesRoute(graph, connection, nav, entry.toRoute<Route.PastMessages>().sessionId)
    }
    composable<Route.TemporaryNote> { entry ->
        NoteRoute(graph, connection, nav, entry.toRoute<Route.TemporaryNote>().sessionId)
    }
}
