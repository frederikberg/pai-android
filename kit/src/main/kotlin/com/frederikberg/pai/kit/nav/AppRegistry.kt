package com.frederikberg.pai.kit.nav

import com.frederikberg.pai.kit.stores.Capabilities

/** One app on the start screen: its id (the one `app_order` names) and who may open it. */
data class AppEntry(
    val id: String,
    val isAvailable: (Capabilities) -> Boolean = { true },
)

/**
 * Every app this phone offers, in the order a person who arranged nothing gets. The start screen is
 * drawn from it in the person's order ([AppOrder]); the ids are the ones every client of the server
 * shares, so an order arranged on another device applies here.
 */
object AppRegistry {
    const val SESSIONS = "sessions"
    const val TODOS = "todos"
    const val ALARM = "alarm"
    const val WEATHER = "weather"
    const val USAGE = "usage"
    const val REPORTS = "reports"
    const val NOTIFICATIONS = "notifications"

    const val QUICK_ACTIONS = "quick-actions"

    val all: List<AppEntry> =
        listOf(
            AppEntry(SESSIONS),
            AppEntry(TODOS) { it.canOpenTodos },
            AppEntry(QUICK_ACTIONS),
            AppEntry(NOTIFICATIONS) { it.canOpenNotifications },
            AppEntry(ALARM) { it.canOpenAlarm },
            AppEntry(WEATHER) { it.canOpenWeather },
            AppEntry(USAGE),
            AppEntry(REPORTS) { it.canOpenReports },
        )

    /** The apps this person may open, in the default order. */
    fun listed(
        capabilities: Capabilities,
        entries: List<AppEntry> = all,
    ): List<AppEntry> = entries.filter { it.isAvailable(capabilities) }
}
