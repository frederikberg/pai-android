package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.kit.settings.parseIsoInstant
import java.time.Duration
import java.time.Instant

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

    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L
    private const val SECONDS_PER_DAY = 86_400L
}
