package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.newsession.NewSessionRoute
import com.frederikberg.pai.ui.PlaceholderScreen

/** Starting a new session. */
fun NavGraphBuilder.composeDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    // Built with the signed-in navigation rather than on the first composer: what an earlier process
    // left queued goes out at once, not only once a composer is opened.
    graph.composerHub(connection)
    composable<Route.NewSession> { entry -> NewSessionRoute(graph, connection, nav, entry.toRoute<Route.NewSession>()) }
    composable<Route.PastMessages> {
        PlaceholderScreen(
            stringResource(R.string.compose_past_messages_title),
            nav::back,
        )
    }
    composable<Route.TemporaryNote> { PlaceholderScreen(stringResource(R.string.compose_note_title), nav::back) }
}
