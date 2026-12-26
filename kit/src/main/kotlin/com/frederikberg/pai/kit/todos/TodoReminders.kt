package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoDefaultNudge
import com.frederikberg.pai.contract.TodoDefaultNudges
import com.frederikberg.pai.contract.TodoNudge
import com.frederikberg.pai.contract.TodoWhen
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** What a reminder counts from. */
sealed interface Reminder {
    /** Rings at a moment of its own. */
    data class At(
        val date: String,
        val time: String,
    ) : Reminder

    /** So many [minutes] before the time the todo is planned for. */
    data class Before(
        val minutes: Int,
    ) : Reminder

    /** At [time], so many [days] before the day of the todo, or before its deadline ([owed]). */
    data class DaysBefore(
        val days: Int,
        val time: String,
        val owed: Boolean = false,
    ) : Reminder
}

/** The person's reminders on one todo: what they are, when they ring, and changing them. */
object TodoReminders {
    /** The hour a day without a time counts from, the server's own. */
    private val MORNING: LocalTime = LocalTime.of(9, 0)

    /**
     * The moment to offer first for a reminder of its own: the time [planned] for, else the morning of its day; always
     * one ahead.
     */
    fun proposed(
        planned: TodoWhen?,
        now: LocalDateTime = LocalDateTime.now(),
    ): LocalDateTime {
        val today = now.toLocalDate()
        planned?.time?.let { time ->
            runCatching { LocalDate.parse(planned.date).atTime(LocalTime.parse(time)) }
                .getOrNull()
                ?.takeIf { it > now }
                ?.let { return it }
        }
        val day = planned?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() }?.takeIf { it > today } ?: today
        val morning = day.atTime(MORNING)
        if (morning > now) return morning
        val nextHour = now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
        return if (nextHour.toLocalDate() == today) nextHour else today.plusDays(1).atTime(MORNING)
    }

    /** The reminders [read] with the todo, as they are after what the person did since. */
    fun of(
        todo: Todo,
        read: List<TodoNudge>,
        state: TodosState,
    ): List<TodoNudge> {
        var all = read
        state.drawn.flatMap { it.ops }.forEach { op ->
            val id = op.text("id")
            when (op.text("op")) {
                "nudge.set" ->
                    if (op.text("todo") == todo.id && all.none { it.id == id }) all = all + nudgeOf(op)
                "nudge.remove" -> all = all.filterNot { it.id == id }
            }
        }
        // One that counts from a day or a deadline goes when that goes.
        val now = state.latest(todo)
        return all.filter {
            it.kind == "at" || if (it.basis == "deadline") now.deadline != null else now.whenDay != null
        }
    }

    internal fun nudgeOf(op: JsonObject): TodoNudge {
        val at = op["at"] as? JsonObject
        val before = op["before"] as? JsonObject

        fun whole(key: String) = (before?.get(key) as? JsonPrimitive)?.intOrNull
        return TodoNudge(
            id = op.text("id").orEmpty(),
            kind = if (at != null) "at" else "before",
            date = at?.text("date"),
            time = at?.text("time") ?: before?.text("time"),
            basis = before?.text("basis"),
            offsetMinutes = whole("minutes"),
            days = whole("days"),
        )
    }

    /** What [nudge] was set as. */
    fun meaning(nudge: TodoNudge): Reminder {
        val time = nudge.time?.take(CLOCK_CHARS)
        val days = nudge.days
        return when {
            nudge.kind == "at" -> Reminder.At(nudge.date.orEmpty(), time ?: MORNING.toString())
            days != null && time != null -> Reminder.DaysBefore(days, time, nudge.basis == "deadline")
            else -> Reminder.Before(nudge.offsetMinutes ?: 0)
        }
    }

    /** When [reminder] rings for [todo], by the person's clock; null while the todo lacks the day it counts from. */
    fun moment(
        reminder: Reminder,
        todo: Todo,
    ): LocalDateTime? {
        fun day(text: String?) = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        fun clock(text: String?) = text?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
        return when (reminder) {
            is Reminder.At -> day(reminder.date)?.atTime(clock(reminder.time) ?: MORNING)
            is Reminder.Before ->
                day(todo.whenDay?.date)
                    ?.atTime(clock(todo.whenDay?.time) ?: MORNING)
                    ?.minusMinutes(reminder.minutes.toLong())
            is Reminder.DaysBefore ->
                day(if (reminder.owed) todo.deadline?.date else todo.whenDay?.date)
                    ?.minusDays(reminder.days.toLong())
                    ?.atTime(clock(reminder.time) ?: MORNING)
        }
    }

    /** What is offered with one press for [todo], the usual ones first; none that would ring before [now]. */
    fun offered(
        todo: Todo,
        now: LocalDateTime,
    ): List<Reminder> {
        val timed = todo.whenDay?.time != null
        val owed = todo.whenDay == null
        val byTime = if (timed) listOf(0, 15, 60).map { Reminder.Before(it) } else emptyList()
        val byDay =
            if (todo.whenDay == null && todo.deadline == null) {
                emptyList()
            } else {
                listOf(0 to "09:00", 1 to "18:00").map { (days, time) -> Reminder.DaysBefore(days, time, owed) }
            }
        return (byTime + byDay).filter { moment(it, todo)?.isAfter(now) == true }
    }

    /** The reminders the person's settings ([defaults]) give [todo] for the day, the time and the deadline it has. */
    fun usual(
        todo: Todo,
        defaults: TodoDefaultNudges?,
    ): List<Reminder> {
        if (defaults == null) return emptyList()

        fun read(
            entry: TodoDefaultNudge,
            owed: Boolean,
        ): Reminder {
            val minutes = entry.minutes
            return if (minutes != null) {
                Reminder.Before(minutes)
            } else {
                Reminder.DaysBefore(entry.days ?: 0, entry.time?.take(CLOCK_CHARS) ?: MORNING.toString(), owed)
            }
        }
        val day = todo.whenDay
        val planned =
            when {
                day == null -> emptyList()
                day.time != null -> defaults.timed
                else -> defaults.day
            }
        return planned.map { read(it, owed = false) } +
            if (todo.deadline == null) emptyList() else defaults.deadline.map { read(it, owed = true) }
    }

    internal fun fields(reminder: Reminder): Pair<String, JsonElement> =
        when (reminder) {
            is Reminder.At ->
                "at" to
                    buildJsonObject {
                        put("date", reminder.date)
                        put("time", reminder.time)
                    }
            is Reminder.Before ->
                "before" to
                    buildJsonObject {
                        put("basis", "when")
                        put("minutes", reminder.minutes)
                    }
            is Reminder.DaysBefore ->
                "before" to
                    buildJsonObject {
                        put("basis", if (reminder.owed) "deadline" else "when")
                        put("days", reminder.days)
                        put("time", reminder.time)
                    }
        }

    private const val CLOCK_CHARS = 5
}

fun TodosStore.addReminder(
    todo: Todo,
    reminder: Reminder,
): String =
    submit(
        listOf(TodoOps.on("nudge.set", todo.id, "id" to JsonPrimitive(newId()), TodoReminders.fields(reminder))),
        "Reminder added",
    )

/** Gives [todo] the reminders of the person's settings in place of those it has from there. */
fun TodosStore.useDefaultReminders(todo: Todo): String =
    submit(listOf(TodoOps.on("nudge.defaults", todo.id)), "Default reminders")

fun TodosStore.removeReminder(nudge: TodoNudge): String =
    submit(listOf(part("nudge.remove", nudge.id)), "Reminder removed")

/** Has a reminder that rang ring again in [minutes]. */
fun TodosStore.snoozeReminder(
    nudge: TodoNudge,
    minutes: Int,
): String =
    submit(listOf(part("nudge.snooze", nudge.id, "minutes" to JsonPrimitive(minutes))), "Reminder put off")
