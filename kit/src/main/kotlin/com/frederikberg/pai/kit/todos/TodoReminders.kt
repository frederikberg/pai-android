package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoNudge
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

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

    private fun nudgeOf(op: JsonObject): TodoNudge {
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

fun TodosStore.removeReminder(nudge: TodoNudge): String =
    submit(listOf(part("nudge.remove", nudge.id)), "Reminder removed")

/** Has a reminder that rang ring again in [minutes]. */
fun TodosStore.snoozeReminder(
    nudge: TodoNudge,
    minutes: Int,
): String =
    submit(listOf(part("nudge.snooze", nudge.id, "minutes" to JsonPrimitive(minutes))), "Reminder put off")
