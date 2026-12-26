package com.frederikberg.pai.todos

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoRepeat
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.todos.DayTone
import com.frederikberg.pai.kit.todos.Reminder
import com.frederikberg.pai.kit.todos.TagColors
import com.frederikberg.pai.kit.todos.TodoColor
import com.frederikberg.pai.kit.todos.TodoDates
import com.frederikberg.pai.kit.todos.TodoRepeats
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHueColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** What every row of a screen is read against: the person's day and hour, and the colours of their tags. */
@Immutable
data class TodoRowLook(
    val today: LocalDate,
    val clock: LocalTime,
    val tags: TagColors,
    /** The page is today's: a row does not say "Today" again. */
    val onToday: Boolean = false,
    /** The day a row stands under, which the row does not say again. */
    val day: LocalDate? = null,
    /** Rows say by how many days they are late instead of the day they were for. */
    val countLate: Boolean = false,
) {
    companion object {
        fun of(
            me: TodosMe?,
            onToday: Boolean = false,
        ) = TodoRowLook(
            TodoDates.today(me?.prefs),
            TodoDates.clock(me?.prefs),
            TagColors(me?.tags.orEmpty()),
            onToday,
        )
    }
}

private fun Pair<Long, Long>.color(dark: Boolean) = Color(if (dark) second else first)

/** A tag, a view or a list in its colour: the pale fill with its text. */
val TodoColor.colors: PaiHueColors
    @Composable @ReadOnlyComposable
    get() =
        PaiColors.current.isDark.let { dark ->
            PaiHueColors(solid = swatch.color(dark), text = chipText.color(dark), container = chip.color(dark))
        }

/** The colour of a symbol that stands on the page itself. */
val TodoColor.onPage: Color
    @Composable @ReadOnlyComposable
    get() = ink.color(PaiColors.current.isDark)

/** The ring of a todo warms as it comes closer. */
val TodoHorizon.ring: Color
    @Composable @ReadOnlyComposable
    get() =
        when (this) {
            TodoHorizon.Now -> PaiColors.current.rose.solid
            TodoHorizon.Week -> PaiColors.current.amber.solid
            TodoHorizon.Soon -> PaiColors.current.sky.solid
            else -> PaiColors.current.on3
        }

val DayTone.ink: Color
    @Composable @ReadOnlyComposable
    get() =
        when (this) {
            DayTone.Late -> PaiColors.current.red.text
            DayTone.Today -> PaiColors.current.amber.text
            DayTone.Soon -> PaiColors.current.sky.text
            DayTone.Later -> PaiColors.current.on3
        }

/** The symbol behind a stored key; an unknown one is a list. */
fun todoIcon(key: String): Int = ICONS[key] ?: PaiIcons.checklist

/** The symbols a view or a list can carry, by the key the server stores, in the order of the web app's picker. */
val ICONS: Map<String, Int> =
    linkedMapOf(
        "sun" to R.drawable.ic_light_mode_fill,
        "calendar" to PaiIcons.calendarMonth,
        "layers" to R.drawable.ic_layers,
        "clock" to PaiIcons.schedule,
        "inbox" to PaiIcons.inbox,
        "done" to PaiIcons.taskAlt,
        "filter" to R.drawable.ic_filter_alt,
        "hash" to R.drawable.ic_tag,
        "list" to PaiIcons.checklist,
        "user" to PaiIcons.person,
        "users" to PaiIcons.group,
        "bug" to R.drawable.ic_bug_report,
        "star" to PaiIcons.star,
        "flag" to PaiIcons.flag,
        "target" to R.drawable.ic_target,
        "zap" to PaiIcons.bolt,
        "heart" to R.drawable.ic_favorite,
        "home" to PaiIcons.home,
        "work" to R.drawable.ic_work,
        "laptop" to R.drawable.ic_laptop_mac,
        "code" to R.drawable.ic_code,
        "mail" to PaiIcons.mail,
        "phone" to R.drawable.ic_call,
        "cart" to R.drawable.ic_shopping_cart,
        "food" to R.drawable.ic_restaurant,
        "coffee" to R.drawable.ic_coffee,
        "money" to R.drawable.ic_account_balance_wallet,
        "repair" to R.drawable.ic_handyman,
        "package" to R.drawable.ic_package_2,
        "gift" to R.drawable.ic_redeem,
        "book" to R.drawable.ic_menu_book,
        "learn" to R.drawable.ic_school,
        "idea" to R.drawable.ic_lightbulb,
        "music" to R.drawable.ic_music_note,
        "film" to R.drawable.ic_movie,
        "game" to R.drawable.ic_sports_esports,
        "art" to PaiIcons.palette,
        "sport" to R.drawable.ic_fitness_center,
        "bike" to R.drawable.ic_directions_bike,
        "mountain" to R.drawable.ic_landscape,
        "travel" to R.drawable.ic_flight,
        "car" to R.drawable.ic_directions_car,
        "health" to R.drawable.ic_stethoscope,
        "plant" to R.drawable.ic_potted_plant,
        "nature" to R.drawable.ic_eco,
        "pet" to R.drawable.ic_pets,
        "baby" to R.drawable.ic_child_care,
        "rocket" to R.drawable.ic_rocket_launch,
        "folder" to R.drawable.ic_folder_open,
        "archive" to PaiIcons.archive,
    )

/** Days, times and repeats of todos in words. */
object TodoWords {
    /** "Today", "Tomorrow", "Sat" ahead within a week, else "12 Dec"; a day gone by is a date but for yesterday. */
    fun day(
        context: Context,
        day: LocalDate,
        today: LocalDate,
    ): String {
        val away = ChronoUnit.DAYS.between(today, day)
        if (away >= -1) return PaiTime.day(context, day, today)
        val pattern =
            DateFormat.getBestDateTimePattern(
                Locale.getDefault(),
                if (day.year ==
                    today.year
                ) {
                    "dMMM"
                } else {
                    "dMMMy"
                },
            )
        return DateTimeFormatter.ofPattern(pattern).format(day)
    }

    /** By how many days the earlier of [todo]'s day and deadline has passed; null when neither has. */
    fun daysLate(
        todo: Todo,
        today: LocalDate,
    ): Int? =
        listOfNotNull(todo.whenDay?.date, todo.deadline?.date)
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .minOrNull()
            ?.let { ChronoUnit.DAYS.between(it, today).toInt() }
            ?.takeIf { it > 0 }

    /** "17:00", or "17:00–18:30" for a todo with a length. */
    fun time(
        context: Context,
        time: String,
        minutes: Int? = null,
    ): String {
        val start = runCatching { LocalTime.parse(time) }.getOrNull() ?: return time

        fun clock(at: LocalTime) =
            PaiTime.clock(
                context,
                LocalDate.ofEpochDay(0).atTime(at).toInstant(ZoneOffset.UTC),
                ZoneOffset.UTC,
            )
        val end = minutes?.takeIf { it > 0 }?.let { "\u2013" + clock(start.plusMinutes(it.toLong())) }.orEmpty()
        return clock(start) + end
    }

    /** "Tomorrow 17:00". [bare]: of today only the time, and nothing at all when it has none. */
    fun planned(
        context: Context,
        day: TodoWhen,
        today: LocalDate,
        bare: Boolean = false,
    ): String? {
        val date = runCatching { LocalDate.parse(day.date) }.getOrNull() ?: return day.date
        val time = day.time?.let { time(context, it, day.minutes) }
        val name = day(context, date, today)
        return when {
            date == today && time != null ->
                if (bare) {
                    time
                } else {
                    context.getString(
                        R.string.kit_day_and_time,
                        name,
                        time,
                    )
                }
            date == today && bare -> null
            time != null -> context.getString(R.string.kit_day_and_time, name, time)
            else -> name
        }
    }

    fun horizon(
        context: Context,
        horizon: TodoHorizon,
    ): String =
        context.getString(
            when (horizon) {
                TodoHorizon.Now -> R.string.todos_horizon_next
                TodoHorizon.Week -> R.string.todos_horizon_week
                TodoHorizon.Soon -> R.string.todos_horizon_soon
                else -> R.string.todos_horizon_whenever
            },
        )

    /** "15 min", "1 h", "1 h 30 min". */
    fun length(
        context: Context,
        minutes: Int,
    ): String =
        when {
            minutes < HOUR -> context.getString(R.string.todos_minutes, minutes)
            minutes % HOUR == 0 -> context.getString(R.string.todos_hours, minutes / HOUR)
            else -> context.getString(R.string.todos_hours_minutes, minutes / HOUR, minutes % HOUR)
        }

    /** "15 minutes", "2 days", "1 hour 30 minutes". */
    fun span(
        context: Context,
        minutes: Int,
    ): String {
        fun some(
            words: Int,
            count: Int,
        ) = context.resources.getQuantityString(words, count, count)
        return when {
            minutes >= DAY && minutes % DAY == 0 -> some(R.plurals.todos_span_days, minutes / DAY)
            minutes < HOUR -> some(R.plurals.todos_span_minutes, minutes)
            minutes % HOUR == 0 -> some(R.plurals.todos_span_hours, minutes / HOUR)
            else ->
                context.getString(
                    R.string.todos_span_two,
                    some(R.plurals.todos_span_hours, minutes / HOUR),
                    some(R.plurals.todos_span_minutes, minutes % HOUR),
                )
        }
    }

    /** What a reminder was set as: "1 hour before", "On the day". */
    fun reminder(
        context: Context,
        reminder: Reminder,
    ): String =
        when (reminder) {
            is Reminder.At -> context.getString(R.string.todos_reminder_own)
            is Reminder.Before ->
                when {
                    reminder.minutes == 0 -> context.getString(R.string.todos_reminder_due_time)
                    reminder.minutes > 0 ->
                        context.getString(R.string.todos_reminder_before, span(context, reminder.minutes))
                    else -> context.getString(R.string.todos_reminder_after, span(context, -reminder.minutes))
                }
            is Reminder.DaysBefore -> {
                val away = span(context, DAY * abs(reminder.days))
                when {
                    reminder.days == 0 && reminder.owed -> context.getString(R.string.todos_reminder_on_deadline)
                    reminder.days == 0 -> context.getString(R.string.todos_reminder_on_day)
                    reminder.days < 0 -> context.getString(R.string.todos_reminder_after, away)
                    reminder.owed -> context.getString(R.string.todos_reminder_before_deadline, away)
                    else -> context.getString(R.string.todos_reminder_before, away)
                }
            }
        }

    /** "Every day", "Every 3 days", "Every week on Mon, Thu", "3 days after it is done". */
    fun repeat(
        context: Context,
        rule: TodoRepeat,
    ): String {
        val until = rule.until?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return round(context, rule)
        return context.getString(R.string.todos_repeat_until, round(context, rule), PaiTime.day(context, until))
    }

    private fun round(
        context: Context,
        rule: TodoRepeat,
    ): String {
        if (rule.mode == TodoRepeats.AFTER_DONE) {
            val span =
                when (rule.unit) {
                    "week" -> R.plurals.todos_span_weeks
                    "month" -> R.plurals.todos_span_months
                    "year" -> R.plurals.todos_span_years
                    else -> R.plurals.todos_span_days
                }
            return context.getString(
                R.string.todos_repeat_after_done,
                context.resources.getQuantityString(span, rule.every, rule.every),
            )
        }
        val unit =
            when (rule.unit) {
                "week" -> R.plurals.todos_every_week
                "month" -> R.plurals.todos_every_month
                "year" -> R.plurals.todos_every_year
                else -> R.plurals.todos_every_day
            }
        val every = context.resources.getQuantityString(unit, rule.every, rule.every)
        val days = TodoRepeats.weekdays(rule)
        val monthDay = TodoRepeats.monthDay(rule)
        return when {
            rule.unit == "week" && days.isNotEmpty() ->
                context.getString(R.string.todos_every_on, every, days.joinToString(", ") { weekday(it) })
            monthDay == TodoRepeats.LAST -> context.getString(R.string.todos_repeat_on_last, every)
            monthDay != null -> context.getString(R.string.todos_repeat_on_day, every, monthDay)
            else -> every
        }
    }

    /** "Mon", in the phone's language. */
    fun weekday(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT_STANDALONE, Locale.getDefault())

    private const val HOUR = 60
    private const val DAY = 1440
}
