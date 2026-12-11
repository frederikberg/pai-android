package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.PlaceholderScreen

/** Open items, and the subagents a session started. */
fun NavGraphBuilder.openItemsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.OpenItems> { PlaceholderScreen(stringResource(R.string.app_open_items), nav::back) }
    composable<Route.Subagents> { PlaceholderScreen(stringResource(R.string.openitems_subagents_title), nav::back) }
}
