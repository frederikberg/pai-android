package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.kit.settings.parseIsoInstant
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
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

    /** Whether the person can settle a hold with Apply or Keep: a lock lifts itself, a principal change by a password. */
    fun resolvable(hold: String?): Boolean = hold == "guard" || hold == "calendar_taken"

    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L
    private const val SECONDS_PER_DAY = 86_400L
}
