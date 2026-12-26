package com.frederikberg.pai.nav

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.BuildConfig
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.settings.SettingsPageRoute
import com.frederikberg.pai.settings.SettingsScreen
import com.frederikberg.pai.ui.PlaceholderScreen
import com.frederikberg.pai.usage.UsageRoute

/** A person's settings, their devices and sign-ins, and the Usage app. */
fun NavGraphBuilder.settingsDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Settings> {
        val me by connection.me.me.collectAsState()
        val capabilities by connection.me.capabilities.collectAsState()
        SettingsScreen(
            pages = SettingsPage.listed(capabilities),
            serverUrl = connection.serverUrl,
            me = me,
            isOwner = capabilities.isOwner,
            versionName = BuildConfig.VERSION_NAME,
            onPage = { nav.open(Route.SettingsPage(it.id)) },
            onSignOut = graph.session::signOut,
            onBack = nav::back,
        )
    }
    composable<Route.SettingsPage> { entry ->
        val category = entry.toRoute<Route.SettingsPage>().category
        val page = SettingsPage.of(category)
        when {
            page != null -> SettingsPageRoute(graph, connection, page, nav::back)
            // A page this build does not know (a link from a newer app) goes back to the list.
            else -> LaunchedEffect(Unit) { nav.back() }
        }
    }
    composable<Route.SignIns> { SettingsPageRoute(graph, connection, SettingsPage.Devices, nav::back) }
    composable<Route.Account> { PlaceholderScreen(stringResource(R.string.settings_account_title), nav::back) }
    firstScreen<Route.Usage>(AppRegistry.USAGE) { UsageRoute(graph, connection, nav::back) }
}
