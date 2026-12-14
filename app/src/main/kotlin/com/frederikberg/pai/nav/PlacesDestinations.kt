package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.alarm.AlarmRoute
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.weather.WeatherRoute

/** The Alarm and Weather apps. */
fun NavGraphBuilder.placesDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Alarm> { AlarmRoute(graph, connection, nav::back) }
    composable<Route.Weather> { WeatherRoute(graph, connection, nav::back) }
}
