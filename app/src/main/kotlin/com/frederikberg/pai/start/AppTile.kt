package com.frederikberg.pai.start

import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.nav.Route

/** How an app of [AppRegistry] appears on the start screen and where it opens. */
data class AppTile(
    val id: String,
    val label: Int,
    val route: Route,
) {
    companion object {
        /** Null for an id this phone has no app for. */
        fun of(id: String): AppTile? =
            when (id) {
                AppRegistry.SESSIONS -> AppTile(id, R.string.app_sessions, Route.Sessions)
                AppRegistry.TODOS -> AppTile(id, R.string.app_todos, Route.Todos())
                AppRegistry.ALARM -> AppTile(id, R.string.app_alarm, Route.Alarm())
                AppRegistry.WEATHER -> AppTile(id, R.string.app_weather, Route.Weather)
                AppRegistry.USAGE -> AppTile(id, R.string.app_usage, Route.Usage)
                AppRegistry.REPORTS -> AppTile(id, R.string.app_reports, Route.Reports)
                AppRegistry.NOTIFICATIONS -> AppTile(id, R.string.notifications_title, Route.Notifications())
                AppRegistry.OPEN_ITEMS -> AppTile(id, R.string.app_open_items, Route.OpenItems)
                else -> null
            }
    }
}
