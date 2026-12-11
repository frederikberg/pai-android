package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The words a rain answer comes down to. */
@Serializable
@JvmInline
value class WeatherVerdict(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Rain = WeatherVerdict("rain")
        val Maybe = WeatherVerdict("maybe")
        val Unlikely = WeatherVerdict("unlikely")
        val Dry = WeatherVerdict("dry")
        val Unknown = WeatherVerdict("unknown")
        val known: Set<String> = setOf(Rain, Maybe, Unlikely, Dry, Unknown).map { it.raw }.toSet()
    }
}

/** Why a part of the answer is missing. */
@Serializable
@JvmInline
value class WeatherReason(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val NoLocation = WeatherReason("no_location")
        val SourceUnavailable = WeatherReason("source_unavailable")
        val known: Set<String> = setOf(NoLocation, SourceUnavailable).map { it.raw }.toSet()
    }
}

/** How much rain an hour holds. */
@Serializable
@JvmInline
value class WeatherIntensity(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val None = WeatherIntensity("none")
        val Light = WeatherIntensity("light")
        val Moderate = WeatherIntensity("moderate")
        val Heavy = WeatherIntensity("heavy")
        val known: Set<String> = setOf(None, Light, Moderate, Heavy).map { it.raw }.toSet()
    }
}

/** The sky as one of eight classes; `night` beside it picks the moon over the sun. */
@Serializable
@JvmInline
value class WeatherSymbol(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Clear = WeatherSymbol("clear")
        val Partly = WeatherSymbol("partly")
        val Cloudy = WeatherSymbol("cloudy")
        val Fog = WeatherSymbol("fog")
        val Rain = WeatherSymbol("rain")
        val Sleet = WeatherSymbol("sleet")
        val Snow = WeatherSymbol("snow")
        val Thunder = WeatherSymbol("thunder")
        val known: Set<String> =
            setOf(Clear, Partly, Cloudy, Fog, Rain, Sleet, Snow, Thunder).map { it.raw }.toSet()
    }
}

/** The compass direction of the nearest rain. */
@Serializable
@JvmInline
value class WeatherDirection(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val known: Set<String> = setOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    }
}

/** How the nearest rain moves over the hour. */
@Serializable
@JvmInline
value class WeatherTrend(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Approaching = WeatherTrend("approaching")
        val Passing = WeatherTrend("passing")
        val Leaving = WeatherTrend("leaving")
        val known: Set<String> = setOf(Approaching, Passing, Leaving).map { it.raw }.toSet()
    }
}

/** The next 60 minutes, from the radar nowcast where it reaches. [method] is `radar` or `forecast`. */
@Serializable
data class WeatherNow(
    val chance: Int? = null,
    val verdict: WeatherVerdict,
    @SerialName("raining_now") val rainingNow: Boolean,
    @SerialName("starts_at") val startsAt: String? = null,
    @SerialName("ends_at") val endsAt: String? = null,
    @SerialName("nearest_km") val nearestKm: Double? = null,
    val direction: WeatherDirection? = null,
    val trend: WeatherTrend? = null,
    val method: String,
    val reason: WeatherReason? = null,
)

/** One hour of the 12-hour strip; the first starts now, mid-hour. */
@Serializable
data class WeatherHour(
    val start: String,
    val chance: Int,
    @SerialName("precipitation_mm") val precipitationMm: Double? = null,
    val intensity: WeatherIntensity,
)

/** The next 12 hours. [method] is `radar+forecast` or `forecast`. */
@Serializable
data class WeatherLater(
    val chance: Int? = null,
    val verdict: WeatherVerdict,
    val at: String? = null,
    val method: String,
    val reason: WeatherReason? = null,
    val hours: List<WeatherHour>,
    @SerialName("heaviest_at") val heaviestAt: String? = null,
    @SerialName("total_mm") val totalMm: Double? = null,
)

/** One of the forecast's 12 hours, the first being the current full hour. */
@Serializable
data class WeatherConditionsHour(
    val start: String,
    /** Whole degrees Celsius. */
    val temp: Int,
    val symbol: WeatherSymbol,
    val night: Boolean,
    val uv: Double? = null,
)

/** The UV index now and its highest of the 12 hours. */
@Serializable
data class WeatherUv(
    val now: Double,
    val peak: Double,
    @SerialName("peak_at") val peakAt: String? = null,
)

/** One calendar day at the person's location; [date] is `YYYY-MM-DD`, the location's own date. */
@Serializable
data class WeatherDay(
    val date: String,
    val symbol: WeatherSymbol,
    @SerialName("temp_max") val tempMax: Int,
    @SerialName("temp_min") val tempMin: Int,
    val chance: Int? = null,
)

/** The forecast beside the rain answer; filled when [reason] is null, otherwise everything else is null, false or empty. */
@Serializable
data class WeatherConditions(
    val reason: WeatherReason? = null,
    val symbol: WeatherSymbol? = null,
    val night: Boolean = false,
    @SerialName("temp_now") val tempNow: Int? = null,
    @SerialName("temp_min") val tempMin: Int? = null,
    @SerialName("temp_max") val tempMax: Int? = null,
    val hours: List<WeatherConditionsHour> = emptyList(),
    val uv: WeatherUv? = null,
    val days: List<WeatherDay> = emptyList(),
)

/** `GET /api/weather`. */
@Serializable
data class WeatherAnswer(
    val location: StoredLocation? = null,
    @SerialName("computed_at") val computedAt: String,
    val now: WeatherNow,
    val later: WeatherLater,
    /** When the radar picture's frame is; null when there is no picture. */
    @SerialName("radar_picture_at") val radarPictureAt: String? = null,
    val attribution: String,
    val conditions: WeatherConditions,
)
