package com.frederikberg.pai.weather

import android.content.Context
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.contract.WeatherAnswer
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.weather.ApiLocationDeviceRemote
import com.frederikberg.pai.kit.weather.ApiLocationRemote
import com.frederikberg.pai.kit.weather.ApiWeatherRemote
import com.frederikberg.pai.kit.weather.LocationDeviceStore
import com.frederikberg.pai.kit.weather.LocationReporter
import com.frederikberg.pai.kit.weather.WeatherPresenter
import com.frederikberg.pai.kit.weather.WeatherStore
import com.frederikberg.pai.kit.weather.weatherSignals
import com.frederikberg.pai.ui.kit.PaiTime
import kotlinx.coroutines.flow.map
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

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

/** Home's line for Weather: how warm it is and the sky. A read brings the radar picture along, so it is spared while fresh. */
fun AppGraph.weatherStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.weather") { scope ->
        val store = weatherStore(connection)
        DerivedStatus(
            scope,
            store.state.map { state -> state.weather?.let { weatherLine(it, appContext) } },
        ) {
            val arrived = store.state.value.arrivedAt
            if (arrived == null || Duration.between(arrived, Instant.now()) > FRESH) store.load()
        }
    }

private fun weatherLine(
    answer: WeatherAnswer,
    context: Context,
): StatusLine? {
    if (answer.location == null) return StatusLine(StatusPart.NoPlace)
    val zone = ZoneId.systemDefault()
    val presenter = WeatherPresenter(Instant.now(), zone, PaiTime.clockWords(context, zone))
    val summary = presenter.summary(answer.conditions) ?: return null
    return StatusLine(
        listOfNotNull(answer.conditions.tempNow?.let(StatusPart::Degrees), StatusPart.Words(summary.sky)),
    )
}

private val FRESH: Duration = Duration.ofMinutes(15)
