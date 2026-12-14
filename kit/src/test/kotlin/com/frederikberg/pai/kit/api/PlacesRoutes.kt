package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.LocationPointReport
import com.frederikberg.pai.kit.net.ApiClient

/** The Alarm and Weather apps and the location they are answered for. */
object PlacesRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "getAlarms" to { getAlarms() },
            "createAlarm" to { createAlarm("2026-12-12T06:30:00+00:00", "Wake up") },
            "deleteAlarm" to { deleteAlarm("a1") },
            "dismissRingingAlarms" to { dismissRingingAlarms() },
            "getWeather" to { getWeather() },
            "getWeatherRadarPicture" to { getWeatherRadarPicture(720) },
            "getStoredLocation" to { getStoredLocation() },
            "getLocationSignInId" to { getLocationSignInId() },
            "setLocationSignInId" to { setLocationSignInId("s1") },
            "postLocationPoints" to {
                postLocationPoints(listOf(LocationPointReport(50.7, 6.1, 1500, "2026-12-11T08:00:00+00:00")))
            },
        )
}
