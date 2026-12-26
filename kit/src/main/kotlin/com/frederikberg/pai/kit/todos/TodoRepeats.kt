package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoRepeat
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.DayOfWeek
import java.time.LocalDate

/** How a todo comes back, as a rule the wire carries. */
object TodoRepeats {
    const val AFTER_DONE = "after_done"
    const val SCHEDULE = "schedule"

    /** The weekdays a weekly rule names, in their order. */
    fun weekdays(rule: TodoRepeat): List<DayOfWeek> =
        ((rule.on as? JsonObject)?.get("weekdays") as? JsonArray)
            .orEmpty()
            .mapNotNull { (it as? JsonPrimitive)?.intOrNull }
            .filter { it in 1..7 }
            .sorted()
            .map(DayOfWeek::of)

    /** The day of the month a rule names: 1 to 31, or [LAST]; null when it names none. */
    fun monthDay(rule: TodoRepeat): Int? {
        val day = (rule.on as? JsonObject)?.get("month_day") as? JsonPrimitive ?: return null
        return day.intOrNull ?: LAST
    }

    const val LAST = -1

    /** [rule] on [days] of the week; without any it says none. */
    fun onWeekdays(
        rule: TodoRepeat,
        days: Collection<DayOfWeek>,
    ): TodoRepeat =
        rule.copy(
            on =
                if (days.isEmpty()) {
                    null
                } else {
                    JsonObject(
                        mapOf(
                            "weekdays" to
                                JsonArray(
                                    days
                                        .map { it.value }
                                        .distinct()
                                        .sorted()
                                        .map(::JsonPrimitive),
                                ),
                        ),
                    )
                },
        )

    /** [rule] counted in another [unit]; the day it named only fits the unit it was named for. */
    fun inUnit(
        rule: TodoRepeat,
        unit: String,
    ): TodoRepeat = if (rule.unit == unit) rule else rule.copy(unit = unit, on = null, anchorDay = null)

    internal fun json(rule: TodoRepeat?): JsonElement {
        if (rule == null) return JsonNull
        return buildJsonObject {
            put("mode", rule.mode)
            put("every", rule.every)
            put("unit", rule.unit)
            put("skip_missed", rule.skipMissed)
            // Weekdays belong to the schedule; a rule that counts from the tick has none.
            rule.on?.takeIf { it != JsonNull && rule.mode == SCHEDULE }?.let { put("on", it) }
            rule.anchorDay?.let { put("anchor_day", it) }
            rule.until?.let { put("until", it) }
        }
    }

    /** The first day of [rule] that is not before [from]. */
    internal fun firstDay(
        rule: TodoRepeat,
        from: LocalDate,
    ): LocalDate {
        val days = weekdays(rule)
        if (days.isEmpty()) return from
        return generateSequence(from) { it.plusDays(1) }.first { it.dayOfWeek in days }
    }
}
