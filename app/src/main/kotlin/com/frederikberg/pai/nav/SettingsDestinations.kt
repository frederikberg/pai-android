package com.frederikberg.pai.nav

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.BuildConfig
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.settings.SettingsPageRoute
import com.frederikberg.pai.settings.SettingsScreen
import com.frederikberg.pai.settings.SignInsRoute
import com.frederikberg.pai.usage.UsageRoute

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
            pages = SettingsPage.listed(capabilities),
            theme = theme,
            serverUrl = connection.serverUrl,
            me = me,
            isOwner = capabilities.isOwner,
            signInsAvailable = capabilities.canRegisterPush,
            versionName = BuildConfig.VERSION_NAME,
            onPage = { nav.open(Route.SettingsPage(it.id)) },
            onSignIns = { nav.open(Route.SignIns) },
            onSignOut = graph.session::signOut,
            onBack = nav::back,
        )
    }
    composable<Route.SettingsPage> { entry ->
        // A page this build does not know (a link from a newer app) falls back to the list.
        val page = SettingsPage.of(entry.toRoute<Route.SettingsPage>().category)
        if (page == null) {
            LaunchedEffect(Unit) { nav.back() }
        } else {
            SettingsPageRoute(graph, connection, page, nav::back)
        }
    }
    composable<Route.SignIns> { SignInsRoute(graph, connection, nav::back) }
    composable<Route.Usage> { UsageRoute(graph, connection, nav::back) }
}
