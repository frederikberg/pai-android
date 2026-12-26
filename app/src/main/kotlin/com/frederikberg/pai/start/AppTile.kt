package com.frederikberg.pai.start

import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiHue

/** How an app of [AppRegistry] looks wherever it is named, and where it opens. */
data class AppTile(
    val id: String,
    val label: Int,
    val route: Route,
    /** In the navigation bar while the person is elsewhere. */
    val icon: Int,
    /** In its tinted square, and in the navigation bar while the person is there. */
    val filledIcon: Int,
    val hue: PaiHue,
) {
    companion object {
        /** Null for an id this phone has no app for. */
        fun of(id: String): AppTile? = tiles[id]

        private val tiles =
            listOf(
                AppTile(
                    AppRegistry.SESSIONS,
                    R.string.app_sessions,
                    Route.Sessions,
                    Sign.Session.icon,
                    Sign.Session.filled,
                    PaiHue.Blue,
                ),
                AppTile(
                    AppRegistry.TODOS,
                    R.string.app_todos,
                    Route.Todos(),
                    Sign.Todos.icon,
                    Sign.Todos.filled,
                    PaiHue.Green,
                ),
                AppTile(
                    AppRegistry.QUICK_ACTIONS,
                    R.string.app_quick_actions,
                    Route.QuickActions(),
                    Sign.QuickActions.icon,
                    Sign.QuickActions.filled,
                    PaiHue.Violet,
                ),
                AppTile(
                    AppRegistry.NOTIFICATIONS,
                    R.string.app_notifications,
                    Route.Notifications(),
                    Sign.NotificationsApp.icon,
                    Sign.NotificationsApp.filled,
                    PaiHue.Rose,
                ),
                AppTile(
                    AppRegistry.ALARM,
                    R.string.app_alarm,
                    Route.Alarm(),
                    Sign.Alarm.icon,
                    Sign.Alarm.filled,
                    PaiHue.Amber,
                ),
                AppTile(
                    AppRegistry.WEATHER,
                    R.string.app_weather,
                    Route.Weather,
                    Sign.Weather.icon,
                    Sign.Weather.filled,
                    PaiHue.Sky,
                ),
                AppTile(
                    AppRegistry.USAGE,
                    R.string.app_usage,
                    Route.Usage,
                    Sign.Usage.icon,
                    Sign.Usage.filled,
                    PaiHue.Teal,
                ),
                AppTile(
                    AppRegistry.REPORTS,
                    R.string.app_reports,
                    Route.Reports(),
                    Sign.Reports.icon,
                    Sign.Reports.filled,
                    PaiHue.Indigo,
                ),
            ).associateBy { it.id }
    }
}
