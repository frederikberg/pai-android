package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoPrefs
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** How near a day is: gone by, today, inside the next seven days, further off. One scale for the day and the deadline. */
enum class DayTone { Late, Today, Soon, Later }

object TodoDates {
    private const val SOON_DAYS = 7

    private fun zone(prefs: TodoPrefs?): ZoneId =
        runCatching { ZoneId.of(prefs?.timezone ?: "") }.getOrDefault(ZoneId.systemDefault())

    /** The day the server calls today for this person: it begins at their rollover hour, not at midnight. */
    fun today(
        prefs: TodoPrefs?,
        now: Instant = Instant.now(),
    ): LocalDate {
        val rollover = runCatching { LocalTime.parse(prefs?.dayRollover.orEmpty()) }.getOrDefault(LocalTime.MIDNIGHT)
        return now.minus(Duration.between(LocalTime.MIDNIGHT, rollover)).atZone(zone(prefs)).toLocalDate()
    }

    fun clock(
        prefs: TodoPrefs?,
        now: Instant = Instant.now(),
    ): LocalTime = now.atZone(zone(prefs)).toLocalTime()

    /** [time] makes a time of today that [clock] has passed late. */
    fun tone(
        date: LocalDate,
        today: LocalDate,
        time: LocalTime? = null,
        clock: LocalTime? = null,
    ): DayTone {
        val away = ChronoUnit.DAYS.between(today, date)
        return when {
            away < 0 || (away == 0L && time != null && clock != null && time < clock) -> DayTone.Late
            away == 0L -> DayTone.Today
            away <= SOON_DAYS -> DayTone.Soon
            else -> DayTone.Later
        }
    }
}
