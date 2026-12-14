package com.frederikberg.pai.kit.alarm

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** How a picked time becomes the instant the server stores. The server reads no local time, so the day is decided here. */
object AlarmTime {
    private val wire = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")

    /** The next moment the wall clock of [zone] shows [hour]:[minute]: today when still ahead, otherwise tomorrow. */
    fun nextOccurrence(
        hour: Int,
        minute: Int,
        now: Instant,
        zone: ZoneId,
    ): Instant {
        val local = now.atZone(zone)
        val today = ZonedDateTime.of(local.toLocalDate(), java.time.LocalTime.of(hour, minute), zone)
        val next =
            if (today.toInstant().isAfter(now)) {
                today
            } else {
                ZonedDateTime.of(local.toLocalDate().plusDays(1), java.time.LocalTime.of(hour, minute), zone)
            }
        return next.toInstant()
    }

    /** [now] plus a duration to the second; null for zero and for a part outside its dial (hours 0-23, minutes and seconds 0-59). */
    fun relativeFireDate(
        hours: Int,
        minutes: Int,
        seconds: Int,
        now: Instant,
    ): Instant? {
        if (hours !in 0..23 || minutes !in 0..59 || seconds !in 0..59) return null
        val total = hours * 3600L + minutes * 60L + seconds
        return if (total > 0) now.truncatedTo(ChronoUnit.SECONDS).plusSeconds(total) else null
    }

    /** ISO 8601 UTC with an explicit `+00:00` offset, the form the server itself writes. */
    fun wireString(
        instant: Instant,
    ): String = wire.format(instant.truncatedTo(ChronoUnit.SECONDS).atZone(ZoneId.of("UTC")))

    /** The instant a server timestamp (ISO 8601 with an offset) names. */
    fun parse(text: String): Instant =
        java.time.OffsetDateTime
            .parse(text)
            .toInstant()

    /** "06:30", with seconds ("06:30:15") only when the alarm has them, on the 24-hour clock of [zone]. */
    fun clockText(
        at: Instant,
        zone: ZoneId,
    ): String {
        val local = at.atZone(zone)
        return (if (local.second == 0) CLOCK else CLOCK_SECONDS).format(local)
    }

    /** "Today", "Tomorrow" or the weekday, relative to [now] in [zone]. */
    fun dayLabel(
        at: Instant,
        now: Instant,
        zone: ZoneId,
    ): String {
        val day = at.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        return when (day) {
            today -> "Today"
            today.plusDays(1) -> "Tomorrow"
            else -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
        }
    }

    private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")
    private val CLOCK_SECONDS = DateTimeFormatter.ofPattern("HH:mm:ss")
}
