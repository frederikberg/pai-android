package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.LocationPointReport
import com.frederikberg.pai.contract.LocationPointsAnswer
import com.frederikberg.pai.contract.LocationPointsRequest
import com.frederikberg.pai.contract.LocationSource
import com.frederikberg.pai.contract.WeatherAnswer
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError

/** The rain and forecast answer for the person's latest reported position. */
suspend fun ApiClient.getWeather(): WeatherAnswer = send(WeatherAnswer.serializer(), "/weather")

/** The radar picture (PNG bytes) about 30 minutes ahead, [size] pixels wide; null where there is no radar. */
suspend fun ApiClient.getWeatherRadarPicture(size: Int): ByteArray? =
    try {
        sendRaw("/weather/radar.png", query("size" to size)).data
    } catch (e: ApiError) {
        if (e.statusCode == 404) null else throw e
    }

/**
 * Reports the phone's latest position. A guest's report moves the position the weather is read for
 * and nothing is kept; a repeated batch changes nothing.
 */
suspend fun ApiClient.postLocationPoints(points: List<LocationPointReport>): LocationPointsAnswer =
    send(
        LocationPointsAnswer.serializer(),
        "/location/points",
        method = "POST",
        body =
            encode(
                LocationPointsRequest.serializer(),
                LocationPointsRequest(LocationSource(CLIENT_SOURCE), points),
            ),
    )
