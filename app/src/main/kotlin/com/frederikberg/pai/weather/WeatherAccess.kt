package com.frederikberg.pai.weather

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.weather.ApiLocationRemote
import com.frederikberg.pai.kit.weather.ApiWeatherRemote
import com.frederikberg.pai.kit.weather.LocationReporter
import com.frederikberg.pai.kit.weather.WeatherStore
import com.frederikberg.pai.kit.weather.weatherSignals

/** The Weather app's store of [connection]. */
fun AppGraph.weatherStore(connection: Connection): WeatherStore =
    connectionStores.get(connection, "places.weather") { scope ->
        WeatherStore(ApiWeatherRemote(connection.api), scope, connection.weatherSignals())
    }

/** Reports this phone's latest coarse position for [connection]'s weather, when the person allowed it. */
fun AppGraph.locationReporter(connection: Connection): LocationReporter =
    connectionStores.get(connection, "places.location") {
        LocationReporter(AndroidPositionProvider(appContext), ApiLocationRemote(connection.api))
    }
