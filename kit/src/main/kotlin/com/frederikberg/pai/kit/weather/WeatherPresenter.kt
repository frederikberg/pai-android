package com.frederikberg.pai.kit.weather

import com.frederikberg.pai.contract.WeatherAnswer
import com.frederikberg.pai.contract.WeatherConditions
import com.frederikberg.pai.contract.WeatherIntensity
import com.frederikberg.pai.contract.WeatherLater
import com.frederikberg.pai.contract.WeatherNow
import com.frederikberg.pai.contract.WeatherReason
import com.frederikberg.pai.contract.WeatherSymbol
import com.frederikberg.pai.contract.WeatherVerdict
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** One of the two rain rows: [value] is the big part ("70 %", "dry all day"), [detail] follows it ("from 15:20"), [caption] sits below. */
data class WeatherRow(
    val verdict: WeatherVerdict,
    val value: String,
    val detail: String?,
    val caption: String?,
)

/** One bar of the 12-hour rain strip: its height is the chance, its colour the intensity, every third carries its hour. */
data class WeatherStripBar(
    val id: String,
    val chance: Int,
    val intensity: WeatherIntensity,
    val label: String?,
)

/** The sky over the next 12 hours beside the temperature now and the span it moves in. */
data class WeatherSummary(
    val symbol: WeatherSymbol,
    val night: Boolean,
    val temperature: String?,
    val sky: String,
    val span: String,
)

/** One hour's temperature bar; [share] (0..1) is its height, every third bar carries a [Mark]. */
data class WeatherTemperatureBar(
    val id: String,
    val share: Double,
    val freezing: Boolean,
    val mark: Mark?,
) {
    data class Mark(
        val symbol: WeatherSymbol,
        val night: Boolean,
        val hour: String,
        val degrees: String,
    )
}

/** The WHO's bands of the UV index. */
enum class UvBand { None, Low, Moderate, High, VeryHigh, Extreme }

/** The UV index now, its 12 hours on one fixed scale and when it peaks. */
data class WeatherUvPanel(
    val value: String,
    val band: UvBand,
    val caption: String,
    val bars: List<Bar>,
) {
    /** [share] is null for an hour without a value: a gap, not a zero. */
    data class Bar(
        val id: String,
        val share: Double?,
        val band: UvBand,
        val label: String?,
    )
}

/** One day of the forecast. */
data class WeatherDayRow(
    val id: String,
    val name: String,
    val symbol: WeatherSymbol,
    val high: String,
    val low: String,
    val chance: String?,
    val rainLikely: Boolean,
)

/** Turns the server's answer into the words on the Weather screen. Times are shown in [zone] on a 24-hour clock. */
class WeatherPresenter(
    private val now: Instant,
    private val zone: ZoneId,
) {
    /** The next hour: "Rain pants now?". */
    fun nowRow(now: WeatherNow): WeatherRow {
        missingAnswer(now.verdict, now.reason)?.let { return WeatherRow(WeatherVerdict.Unknown, "–", null, it) }
        val start = now.startsAt?.let(::instant)
        val detail = if (!now.rainingNow && start != null) "from ${clock(start)}" else null
        return WeatherRow(now.verdict, now.chance?.let(::percent) ?: verdictWord(now.verdict), detail, nowCaption(now))
    }

    /** The next twelve hours: "Pack them?". */
    fun laterRow(later: WeatherLater): WeatherRow {
        missingAnswer(later.verdict, later.reason)?.let { return WeatherRow(WeatherVerdict.Unknown, "–", null, it) }
        if (later.verdict == WeatherVerdict.Dry) return WeatherRow(WeatherVerdict.Dry, "dry all day", null, null)
        val detail = later.at?.let(::instant)?.let { "from ~${dayClock(it)}" }
        // The headline chance can belong to a later hour than the start, so the caption names when the rain is heaviest.
        val parts = mutableListOf<String>()
        later.heaviestAt?.let(::instant)?.let { parts += "heaviest ~${dayClock(it)}" }
        later.totalMm?.takeIf { it >= 0.1 }?.let { parts += "about ${millimetres(it)} in total" }
        if (later.method == "forecast") parts += "from the forecast, no radar here"
        return WeatherRow(
            later.verdict,
            later.chance?.let(::percent) ?: verdictWord(later.verdict),
            detail,
            parts.joinToString(" · ").ifEmpty { null },
        )
    }

    /** The 12 hours as bars; empty when the answer has none. */
    fun strip(later: WeatherLater): List<WeatherStripBar> {
        if (later.verdict == WeatherVerdict.Unknown) return emptyList()
        return later.hours.mapIndexed { index, hour ->
            WeatherStripBar(
                hour.start,
                hour.chance,
                hour.intensity,
                if (index % 3 ==
                    0
                ) {
                    hourOfDay(instant(hour.start))
                } else {
                    null
                },
            )
        }
    }

    /** Null when the forecast did not answer. */
    fun summary(conditions: WeatherConditions): WeatherSummary? {
        val symbol = conditions.symbol ?: return null
        val high = conditions.tempMax ?: return null
        val low = conditions.tempMin ?: return null
        return WeatherSummary(
            symbol,
            conditions.night,
            conditions.tempNow?.let(::degrees),
            skyWord(symbol, conditions.night),
            "High ${degrees(high)} · low ${degrees(low)} in the next 12 hours",
        )
    }

    /** One line in place of the forecast when its source failed; the rain rows stand without it. */
    fun forecastNote(conditions: WeatherConditions): String? =
        if (conditions.reason == WeatherReason.SourceUnavailable) {
            "Forecast unreachable · temperature, UV and the next days are missing"
        } else {
            null
        }

    /** The hours between their lowest and highest temperature; the lowest keeps a quarter of the height and a flat day sits at half. */
    fun temperatureBars(conditions: WeatherConditions): List<WeatherTemperatureBar> {
        val hours = conditions.hours
        val low = hours.minOfOrNull { it.temp } ?: return emptyList()
        val high = hours.maxOf { it.temp }
        return hours.mapIndexed { index, hour ->
            val share = if (high == low) 0.5 else 0.25 + 0.75 * (hour.temp - low) / (high - low)
            val mark =
                if (index % 3 == 0) {
                    WeatherTemperatureBar.Mark(
                        hour.symbol,
                        hour.night,
                        hourOfDay(instant(hour.start)),
                        degrees(hour.temp),
                    )
                } else {
                    null
                }
            WeatherTemperatureBar(hour.start, share, hour.temp <= 0, mark)
        }
    }

    /** Null when the forecast carries no UV index. */
    fun uv(conditions: WeatherConditions): WeatherUvPanel? {
        val uv = conditions.uv ?: return null
        val peakAt = uv.peakAt?.let(::instant)
        val caption =
            if (peakAt != null && whole(uv.peak) > 0) {
                "Peak ${whole(uv.peak)} (${bandWord(uvBand(uv.peak))}) at ${dayClock(peakAt)}"
            } else {
                "No UV in the next 12 hours"
            }
        val bars =
            conditions.hours.mapIndexed { index, hour ->
                WeatherUvPanel.Bar(
                    hour.start,
                    hour.uv?.let { minOf(it, UV_SCALE_MAX) / UV_SCALE_MAX },
                    hour.uv?.let(::uvBand) ?: UvBand.None,
                    if (index % 3 == 0) hourOfDay(instant(hour.start)) else null,
                )
            }
        return WeatherUvPanel("${whole(uv.now)}", uvBand(uv.now), caption, bars)
    }

    /** Today and the days after it, each named from its date as written (the location's own calendar day). */
    fun days(conditions: WeatherConditions): List<WeatherDayRow> =
        conditions.days.mapIndexed { index, day ->
            val name =
                if (index == 0) {
                    "Today"
                } else {
                    runCatching {
                        LocalDate.parse(day.date).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                    }.getOrDefault(day.date)
                }
            WeatherDayRow(
                day.date,
                name,
                day.symbol,
                degrees(day.tempMax),
                degrees(day.tempMin),
                day.chance?.let(::percent),
                (day.chance ?: 0) >= RAIN_LIKELY_CHANCE,
            )
        }

    /** The index as the whole number its bands are known by: 2.5 is 3, moderate. */
    fun uvBand(uv: Double): UvBand =
        when (whole(uv)) {
            in 11..Int.MAX_VALUE -> UvBand.Extreme
            in 8..10 -> UvBand.VeryHigh
            in 6..7 -> UvBand.High
            in 3..5 -> UvBand.Moderate
            in 1..2 -> UvBand.Low
            else -> UvBand.None
        }

    fun bandWord(band: UvBand): String =
        when (band) {
            UvBand.None -> "none"
            UvBand.Low -> "low"
            UvBand.Moderate -> "moderate"
            UvBand.High -> "high"
            UvBand.VeryHigh -> "very high"
            UvBand.Extreme -> "extreme"
        }

    /** The sky's classes in words; a clear night is not sunny. */
    fun skyWord(
        symbol: WeatherSymbol,
        night: Boolean,
    ): String =
        when (symbol) {
            WeatherSymbol.Clear -> if (night) "Clear" else "Sunny"
            WeatherSymbol.Partly -> "Partly cloudy"
            WeatherSymbol.Cloudy -> "Cloudy"
            WeatherSymbol.Fog -> "Fog"
            WeatherSymbol.Rain -> "Rain"
            WeatherSymbol.Sleet -> "Sleet"
            WeatherSymbol.Snow -> "Snow"
            WeatherSymbol.Thunder -> "Thunderstorm"
            else -> symbol.raw
        }

    /** An amount of rain as people say it: whole millimetres from 2 up, one decimal below. */
    fun millimetres(amount: Double): String =
        if (amount >= 2) "${amount.roundToInt()} mm" else String.format(Locale.ROOT, "%.1f mm", amount)

    /** "Aachen · 5 min ago · Radar: DWD · Forecast: Open-Meteo"; just the attribution when no location is stored. */
    fun footer(weather: WeatherAnswer): String {
        val parts = mutableListOf<String>()
        weather.location?.let { location ->
            location.place?.takeIf { it.isNotEmpty() }?.let { parts += it }
            parts += age(instant(location.recordedAt))
        }
        parts += weather.attribution
        return parts.joinToString(" · ")
    }

    /** The line over an answer a read could not replace. */
    fun staleNote(since: Instant): String = "Not updated since ${clock(since)}"

    /** How long ago a moment was, in the coarsest unit that is honest. */
    fun age(moment: Instant): String {
        val seconds = maxOf(0L, now.epochSecond - moment.epochSecond)
        return when {
            seconds < 90 -> "just now"
            seconds < 3600 -> "${(seconds / 60.0).roundToInt()} min ago"
            seconds < 86_400 -> "${(seconds / 3600.0).roundToInt()} h ago"
            else -> "${(seconds / 86_400.0).roundToInt()} d ago"
        }
    }

    private fun missingAnswer(
        verdict: WeatherVerdict,
        reason: WeatherReason?,
    ): String? =
        when (reason) {
            WeatherReason.NoLocation -> "No position has been reported from a phone yet"
            WeatherReason.SourceUnavailable -> "The weather sources are not answering right now"
            else -> if (verdict == WeatherVerdict.Unknown) "No answer yet" else null
        }

    private fun nowCaption(now: WeatherNow): String? {
        if (now.rainingNow) {
            val end = now.endsAt?.let(::instant) ?: return "raining now"
            return "raining now · until ${clock(end)}"
        }
        return when (now.verdict) {
            WeatherVerdict.Rain, WeatherVerdict.Maybe, WeatherVerdict.Unlikely -> {
                val km = now.nearestKm
                if (km != null) {
                    var text = "showers ${distance(km)}"
                    now.direction?.let { text += " ${it.raw}" }
                    now.trend?.let(::trendSuffix)?.let { text += ", $it" }
                    text
                } else if (now.method == "forecast") {
                    "from the forecast, no radar here"
                } else {
                    null
                }
            }
            WeatherVerdict.Dry ->
                if (now.method ==
                    "forecast"
                ) {
                    "dry in the forecast, no radar here"
                } else {
                    "dry around you"
                }
            else -> null
        }
    }

    private fun trendSuffix(trend: com.frederikberg.pai.contract.WeatherTrend): String? =
        when (trend) {
            com.frederikberg.pai.contract.WeatherTrend.Approaching -> "closing in"
            com.frederikberg.pai.contract.WeatherTrend.Passing -> "passing"
            com.frederikberg.pai.contract.WeatherTrend.Leaving -> "moving away"
            else -> null
        }

    private fun verdictWord(verdict: WeatherVerdict): String =
        when (verdict) {
            WeatherVerdict.Rain -> "rain"
            WeatherVerdict.Maybe -> "maybe"
            WeatherVerdict.Unlikely -> "unlikely"
            WeatherVerdict.Dry -> "dry"
            else -> "–"
        }

    private fun percent(chance: Int) = "$chance %"

    private fun distance(km: Double) = if (km < 1) "under 1 km" else "${km.roundToInt()} km"

    private fun degrees(temp: Int) = "$temp°"

    private fun whole(uv: Double) = uv.roundToInt()

    private fun instant(text: String): Instant =
        java.time.OffsetDateTime
            .parse(text)
            .toInstant()

    private fun clock(moment: Instant): String = CLOCK.format(moment.atZone(zone))

    private fun hourOfDay(moment: Instant): String = HOUR.format(moment.atZone(zone))

    /** The clock time, prefixed with "tomorrow" when it falls on another day than now. */
    private fun dayClock(moment: Instant): String =
        if (moment.atZone(zone).toLocalDate() ==
            now.atZone(zone).toLocalDate()
        ) {
            clock(moment)
        } else {
            "tomorrow ${clock(moment)}"
        }

    companion object {
        /** The top of the UV bars' scale: fixed, so a bar means the same in July and in November. */
        const val UV_SCALE_MAX = 11.0

        /** The chance of rain from which a day's figure is tinted. */
        const val RAIN_LIKELY_CHANCE = 10

        private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
        private val HOUR = DateTimeFormatter.ofPattern("HH")
    }
}
