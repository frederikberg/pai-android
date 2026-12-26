package com.frederikberg.pai.nav

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.alarm.AlarmRoute
import com.frederikberg.pai.alarm.RingSettingsRoute
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.weather.WeatherRoute

/** The Alarm and Weather apps. */
fun NavGraphBuilder.placesDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    firstScreen<Route.Alarm>(AppRegistry.ALARM) { entry ->
        AlarmRoute(
            graph,
            connection,
            create = entry.toRoute<Route.Alarm>().create,
            onRingSettings = { nav.open(Route.AlarmRingSettings) },
            onBack = nav::back,
        )
    }
    composable<Route.AlarmRingSettings> { RingSettingsRoute(graph, connection, nav::back) }
    firstScreen<Route.Weather>(AppRegistry.WEATHER) { WeatherRoute(graph, connection, nav::back) }
}
