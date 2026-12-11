package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.PlaceholderScreen

/** The Todos app: its home and one view or list. */
fun NavGraphBuilder.todosDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Todos> { PlaceholderScreen(stringResource(R.string.app_todos), nav::back) }
    composable<Route.TodosPage> { PlaceholderScreen(stringResource(R.string.app_todos), nav::back) }
}
