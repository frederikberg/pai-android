package com.frederikberg.pai.nav

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.BuildConfig
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.playback.VOICES_CATEGORY
import com.frederikberg.pai.playback.VoicesRoute
import com.frederikberg.pai.settings.SettingsScreen
import com.frederikberg.pai.ui.PlaceholderScreen

/** A person's settings, their devices and sign-ins, and the Usage app. */
fun NavGraphBuilder.settingsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Settings> {
        val theme by graph.preferences.theme.collectAsState()
        val me by connection.me.me.collectAsState()
        val capabilities by connection.me.capabilities.collectAsState()
        SettingsScreen(
            theme = theme,
            serverUrl = connection.serverUrl,
            me = me,
            isOwner = capabilities.isOwner,
            versionName = BuildConfig.VERSION_NAME,
            onTheme = graph.preferences::setTheme,
            onSignOut = graph.session::signOut,
            onBack = nav::back,
        )
    }
    composable<Route.SettingsPage> { entry ->
        when (entry.toRoute<Route.SettingsPage>().category) {
            VOICES_CATEGORY -> VoicesRoute(graph, connection, nav::back)
            else -> PlaceholderScreen(stringResource(R.string.settings_title), nav::back)
        }
    }
    composable<Route.SignIns> { PlaceholderScreen(stringResource(R.string.settings_sign_ins_title), nav::back) }
    composable<Route.Usage> { PlaceholderScreen(stringResource(R.string.app_usage), nav::back) }
}
