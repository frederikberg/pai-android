package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.PlaceholderScreen

/** The Alarm and Weather apps. */
fun NavGraphBuilder.placesDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Alarm> { PlaceholderScreen(stringResource(R.string.app_alarm), nav::back) }
    composable<Route.Weather> { PlaceholderScreen(stringResource(R.string.app_weather), nav::back) }
}
