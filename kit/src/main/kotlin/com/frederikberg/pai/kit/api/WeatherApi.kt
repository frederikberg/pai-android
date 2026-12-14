package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.LocationPointReport
import com.frederikberg.pai.contract.LocationPointsAnswer
import com.frederikberg.pai.contract.LocationPointsRequest
import com.frederikberg.pai.contract.LocationSource
import com.frederikberg.pai.contract.SettingsResponse
import com.frederikberg.pai.contract.StoredLocation
import com.frederikberg.pai.contract.WeatherAnswer
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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

/** The latest position the server holds for the caller; null while nothing was ever reported. */
suspend fun ApiClient.getStoredLocation(): StoredLocation? =
    try {
        send(StoredLocation.serializer(), "/location")
    } catch (e: ApiError) {
        if (e.statusCode == 404) null else throw e
    }

/** The sign-in the person picked to report their location (their setting `location_sign_in_id`), null for none. */
suspend fun ApiClient.getLocationSignInId(): String? =
    (send(SettingsResponse.serializer(), "/settings").person[LOCATION_SIGN_IN_KEY] as? JsonPrimitive)?.contentOrNull

/** Picks the sign-in that reports the location, or none. A sign-in that is not the caller's own is a 422. */
suspend fun ApiClient.setLocationSignInId(signInId: String?) {
    val patch = JsonObject(mapOf(LOCATION_SIGN_IN_KEY to (signInId?.let(::JsonPrimitive) ?: JsonNull)))
    send(JsonObject.serializer(), "/settings/person", method = "PATCH", body = encode(JsonObject.serializer(), patch))
}

private const val LOCATION_SIGN_IN_KEY = "location_sign_in_id"
