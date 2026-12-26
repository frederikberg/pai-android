package com.frederikberg.pai.nav

import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.alarm.AlarmRoute
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.PlaceholderScreen
import com.frederikberg.pai.weather.WeatherRoute

/** The Alarm and Weather apps. */
fun NavGraphBuilder.placesDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.Alarm>(AppRegistry.ALARM) { AlarmRoute(graph, connection, nav::back) }
    composable<Route.AlarmRingSettings> { PlaceholderScreen(stringResource(R.string.places_ring_title), nav::back) }
    firstScreen<Route.Weather>(AppRegistry.WEATHER) { WeatherRoute(graph, connection, nav::back) }
}
