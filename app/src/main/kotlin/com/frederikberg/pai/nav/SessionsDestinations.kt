package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.sessions.SessionsRoute
import com.frederikberg.pai.ui.PlaceholderScreen

/** The session list, and what there is to know about one session. */
fun NavGraphBuilder.sessionsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.Sessions>(AppRegistry.SESSIONS) { SessionsRoute(graph, connection, nav) }
    composable<Route.SessionDetails> { PlaceholderScreen(stringResource(R.string.sessions_details_title), nav::back) }
}
