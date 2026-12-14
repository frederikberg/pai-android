package com.frederikberg.pai.weather

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.weather.ApiLocationDeviceRemote
import com.frederikberg.pai.kit.weather.ApiLocationRemote
import com.frederikberg.pai.kit.weather.ApiWeatherRemote
import com.frederikberg.pai.kit.weather.LocationDeviceStore
import com.frederikberg.pai.kit.weather.LocationReporter
import com.frederikberg.pai.kit.weather.WeatherStore
import com.frederikberg.pai.kit.weather.weatherSignals

/** The Weather app's store of [connection]. */
fun AppGraph.weatherStore(connection: Connection): WeatherStore =
    connectionStores.get(connection, "places.weather") { scope ->
        WeatherStore(ApiWeatherRemote(connection.api), scope, connection.weatherSignals())
    }

/** Which of the person's devices reports their location, for [connection]. */
fun AppGraph.locationDevices(connection: Connection): LocationDeviceStore =
    connectionStores.get(connection, "places.locationDevices") {
        LocationDeviceStore(ApiLocationDeviceRemote(connection.api))
    }

/** Reports this phone's latest coarse position for [connection]'s weather, while the person picked this phone and allowed it. */
fun AppGraph.locationReporter(connection: Connection): LocationReporter =
    connectionStores.get(connection, "places.location") {
        LocationReporter(
            AndroidPositionProvider(appContext),
            ApiLocationRemote(connection.api),
            locationDevices(connection)::reportsFromThisPhone,
        )
    }
