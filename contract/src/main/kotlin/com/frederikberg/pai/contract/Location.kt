package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which kind of client reported a position; the server accepts `ios`, `web` and `android`. */
@Serializable
@JvmInline
value class LocationSource(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Ios = LocationSource("ios")
        val Web = LocationSource("web")
        val Android = LocationSource("android")
        val known: Set<String> = setOf(Ios, Web, Android).map { it.raw }.toSet()
    }
}

/** What a reported point is: a plain fix, or one of the owner's visit and region events. */
@Serializable
@JvmInline
value class LocationPointKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Fix = LocationPointKind("fix")
        val VisitArrive = LocationPointKind("visit_arrive")
        val VisitDepart = LocationPointKind("visit_depart")
        val RegionEnter = LocationPointKind("region_enter")
        val RegionExit = LocationPointKind("region_exit")
        val known: Set<String> =
            setOf(Fix, VisitArrive, VisitDepart, RegionEnter, RegionExit).map { it.raw }.toSet()
    }
}

/** The person's latest reported position, which the weather is answered for. */
@Serializable
data class StoredLocation(
    val lat: Double,
    val lon: Double,
    /** The place's name as the reporting device resolved it; a browser sends none. */
    val place: String? = null,
    @SerialName("recorded_at") val recordedAt: String,
    @SerialName("accuracy_m") val accuracyM: Double? = null,
    val source: LocationSource,
)

/** One point of `POST /api/location/points`; [recordedAt] is an ISO 8601 instant with an offset. */
@Serializable
data class LocationPointReport(
    val lat: Double,
    val lon: Double,
    @SerialName("accuracy_m") val accuracyM: Int? = null,
    @SerialName("recorded_at") val recordedAt: String,
    val kind: LocationPointKind? = null,
    @SerialName("place_id") val placeId: String? = null,
    val locality: String? = null,
)

/** `POST /api/location/points`: 1 to 500 points. */
@Serializable
data class LocationPointsRequest(
    val source: LocationSource,
    val points: List<LocationPointReport>,
)

/** What the points route answers. [history] is false for a guest: the latest position moved, nothing is kept. */
@Serializable
data class LocationPointsAnswer(
    val stored: Int,
    val merged: Int,
    val rejected: Int,
    val history: Boolean,
    @SerialName("places_version") val placesVersion: String? = null,
)
