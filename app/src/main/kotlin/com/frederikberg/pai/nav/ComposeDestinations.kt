package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.PlaceholderScreen

/** Starting a new session. */
fun NavGraphBuilder.composeDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.NewSession> { PlaceholderScreen(stringResource(R.string.compose_new_session_title), nav::back) }
}
