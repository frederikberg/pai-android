package com.frederikberg.pai.ui.kit

import android.content.Context
import android.text.format.DateFormat
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.time.ClockWords
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Days and times in words, the same on every screen: the one place a date or a time of day is formatted for a person
 * (`TimeFormatGuardTest` holds it so). Order and names follow the phone's language, 12 or 24 hours its setting.
 */
object PaiTime {
    /** "17:12" or "5:12 PM". */
    fun clock(
        context: Context,
        at: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = format(if (DateFormat.is24HourFormat(context)) "Hm" else "hma").withZone(zone).format(at)

    /** A day as near as it is: "Today", "Tomorrow", "Yesterday", "Mon" within a week, else "12 Dec", with the year when it is another. */
    fun day(
        context: Context,
        day: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): String {
        val away = ChronoUnit.DAYS.between(today, day)
        return when {
            away == 0L -> context.getString(R.string.kit_today)
            away == 1L -> context.getString(R.string.kit_tomorrow)
            away == -1L -> context.getString(R.string.kit_yesterday)
            away in -6..6 -> format("EEE").format(day)
            else -> date(day, today)
        }
    }

    /** "12 Dec", with the year when it is not [today]'s: a day by its date, however near it is. */
    fun date(
        day: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): String = format(if (day.year == today.year) "dMMM" else "dMMMy").format(day)

    /** "Thu 17 Dec", with the year when it is not [today]'s: for headings and records of single days. */
    fun weekdayDate(
        day: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): String = format(if (day.year == today.year) "EEEdMMM" else "EEEdMMMy").format(day)

    /** "January", "January 2027". */
    fun month(
        month: YearMonth,
        today: LocalDate = LocalDate.now(),
    ): String = format(if (month.year == today.year) "LLLL" else "LLLLy").format(month.atDay(1))

    /** "Sat". */
    fun weekday(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())

    /** The times of day of [zone] for code that has no [Context] of its own. */
    fun clockWords(
        context: Context,
        zone: ZoneId,
    ): ClockWords =
        object : ClockWords {
            override fun time(at: Instant) = clock(context, at, zone)

            override fun hour(at: Instant): String {
                // Not the locale's best pattern for 24 hours, which adds a word in some languages ("14 Uhr").
                val format = if (DateFormat.is24HourFormat(context)) DateTimeFormatter.ofPattern("HH") else format("ha")
                return format.withZone(zone).format(at)
            }
        }

    /** "Today 17:00", "Tomorrow 07:00", "12 Dec 07:00". */
    fun dayAndClock(
        context: Context,
        at: Instant,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val day = day(context, at.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate())
        return context.getString(R.string.kit_day_and_time, day, clock(context, at, zone))
    }

    /** [dayAndClock] as it stands in the middle of a sentence: "today 17:00", "Mon 17:00". */
    fun inSentence(
        context: Context,
        at: Instant,
        now: Instant = Instant.now(),
    ): String {
        val words = dayAndClock(context, at, now)
        val near = listOf(R.string.kit_today, R.string.kit_tomorrow, R.string.kit_yesterday)
        return if (near.any {
                words.startsWith(
                    context.getString(it),
                )
            }
        ) {
            words.replaceFirstChar { it.lowercase() }
        } else {
            words
        }
    }

    /** When something last happened, for the end of a row: the time today, else the day. */
    fun moment(
        context: Context,
        at: Instant,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val day = at.atZone(zone).toLocalDate()
        val today = now.atZone(zone).toLocalDate()
        return if (day == today) clock(context, at, zone) else day(context, day, today)
    }

    /** "Friday, 25 December". */
    fun longDay(day: LocalDate): String = format("EEEEdMMMM").format(day)

    private fun format(skeleton: String): DateTimeFormatter {
        val locale = Locale.getDefault()
        return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    }
}
