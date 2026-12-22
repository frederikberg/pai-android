package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarLinkState
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.kit.settings.parseIsoInstant
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the Calendar section says about a link, worked out once so every surface agrees. */
object CalendarRows {
    /** How long ago the link was last checked successfully (`40 s`, `5 min`, `3 h`, `2 d`), or null when it never was. */
    fun checkedAgo(
        link: CalendarLink,
        now: Instant,
    ): String? {
        val at = parseIsoInstant(link.lastOkAt) ?: return null
        val seconds = Duration.between(at, now).seconds.coerceAtLeast(0)
        return when {
            seconds < SECONDS_PER_MINUTE -> "$seconds s"
            seconds < SECONDS_PER_HOUR -> "${seconds / SECONDS_PER_MINUTE} min"
            seconds < SECONDS_PER_DAY -> "${seconds / SECONDS_PER_HOUR} h"
            else -> "${seconds / SECONDS_PER_DAY} d"
        }
    }

    /** Whether the last check failed after the last good one, so the error is what is true now. */
    fun failing(link: CalendarLink): Boolean {
        if (link.lastError.isNullOrBlank()) return false
        val ok = parseIsoInstant(link.lastOkAt) ?: return true
        val pass = parseIsoInstant(link.lastPassAt) ?: return true
        return pass.isAfter(ok)
    }

    /** Whether a link that should be running has finished no sync for hours (the server's `stalled_since`). */
    fun stalled(link: CalendarLink): Boolean = link.state == CalendarLinkState.Active && link.stalledSince != null

    /** The person's zone from the overview, the device's when the server named none this app can read. */
    fun zoneOf(timezone: String): ZoneId = runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneId.systemDefault())

    /** An activity line's ISO [at] as a day and time in [zone] ("Mon 21 Dec, 14:05", with the year when it is not [today]'s). */
    fun timeWords(
        at: String?,
        zone: ZoneId,
        today: LocalDate,
    ): String? {
        val instant = parseIsoInstant(at) ?: return null
        val time = instant.atZone(zone)
        val pattern = if (time.year == today.year) "EEE d MMM, HH:mm" else "EEE d MMM yyyy, HH:mm"
        return time.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
    }

    /** The lines a person can take back come first (each has an Undo), the calendar's own writes after; newest first in each. */
    fun activityOrder(lines: List<CalendarActivityLine>): List<CalendarActivityLine> =
        lines.filter { it.changeId != null } + lines.filter { it.changeId == null }

    /** A left-alone event's ISO [day] in words ("Thu 17 Dec"), with the year when it is not [today]'s; as given if unreadable. */
    fun dayWords(
        day: String,
        today: LocalDate,
    ): String {
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return day
        val pattern = if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy"
        return date.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
    }

    /** Who an account is: the user name and the host it signs in to, so two accounts on one host read apart. */
    fun accountName(account: CalendarAccount): String =
        "${account.username} at ${account.hosts.firstOrNull() ?: account.serverUrl}"

    /**
     * The calendar to offer first until the person picks: the usable one holding the most events of this app's own
     * todos from an earlier connection, so reconnecting does not leave the todos twice in the person's calendars.
     * Null when none holds any, which leaves a new calendar the default.
     */
    fun recommended(calendars: List<CalendarInfo>): CalendarInfo? =
        calendars
            .filter { it.todoEvents > 0 && !it.linked && !it.tooLarge && it.writable && it.holdsEvents }
            .maxByOrNull { it.todoEvents }

    /** The name a new calendar gets: "Todos", or "Todos 2" and on when the account has one by that name already. */
    fun newCalendarName(taken: Collection<String>): String {
        val names = taken.map { it.trim().lowercase() }.toSet()
        var name = ConnectForm.DEFAULT_CALENDAR_NAME
        var n = 2
        while (name.lowercase() in names) name = "${ConnectForm.DEFAULT_CALENDAR_NAME} ${n++}"
        return name
    }

    /** The text a tag is matched by: no leading `#` or `@`, any case. */
    fun tagKey(text: String): String =
        text
            .trim()
            .trimStart('#', '@')
            .trim()
            .lowercase()

    /** The tag of [tags] that [text] names in [listId], or null (also for an empty text). */
    fun matchingTag(
        tags: List<TodoTag>,
        listId: String?,
        text: String,
    ): TodoTag? {
        val key = tagKey(text)
        return if (key.isEmpty()) null else tags.firstOrNull { it.listId == listId && it.name.lowercase() == key }
    }

    /** What "Apply it" does to the person's todos, so its label says so. */
    sealed interface Apply {
        /** The stopped pass changes no todo (or there is no reading of it). */
        data object Stopped : Apply

        data class TakeDayOff(
            val todos: Int,
        ) : Apply

        data class Delete(
            val todos: Int,
        ) : Apply

        data class Change(
            val todos: Int,
        ) : Apply
    }

    /** Names the effect of applying [plan] by the kinds of todo change it holds. */
    fun applyOf(plan: CalendarPreview?): Apply {
        if (plan == null || plan.effectsTotal == 0) return Apply.Stopped
        val total = plan.effectsTotal
        val kinds = plan.effects.map { it.kind }.toSet()
        val whole = plan.effects.size == total
        return when {
            kinds.size == 1 && "unschedule" in kinds && whole -> Apply.TakeDayOff(total)
            kinds.size == 1 && "delete" in kinds && whole -> Apply.Delete(total)
            else -> Apply.Change(total)
        }
    }

    /**
     * How many todos each kind of effect of [plan] changes, in the order of first appearance, when the plan lists
     * every one of them; empty when it lists only some (the counts would be wrong) or none.
     */
    fun kindCounts(plan: CalendarPreview?): List<Pair<String, Int>> {
        if (plan == null || plan.effectsTotal == 0 || plan.effects.size != plan.effectsTotal) return emptyList()
        return plan.effects
            .groupingBy { it.kind }
            .eachCount()
            .toList()
    }

    /** Whether the person can settle a hold with Apply or Keep: a lock lifts itself, a principal change by a password. */
    fun resolvable(hold: String?): Boolean = hold == "guard" || hold == "calendar_taken"

    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L
    private const val SECONDS_PER_DAY = 86_400L
}
