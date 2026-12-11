package com.frederikberg.pai.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.AppOrderEdit
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.settings.SettingsState
import com.frederikberg.pai.push.PushSettingsSection
import kotlinx.coroutines.launch

/**
 * One page of a person's settings wired to the connection's registry. Writes run in the app's own
 * scope, so a switch pressed just before leaving the page still reaches the server and is rolled
 * back only if the server refuses it.
 */
@Composable
fun SettingsPageRoute(
    graph: AppGraph,
    connection: Connection,
    page: SettingsPage,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.settingsStore(connection) }
    val devices = remember(graph, connection) { graph.pushDevicesStore(connection) }
    val state by store.state.collectAsState()
    val devicesState by devices.state.collectAsState()
    val capabilities by connection.me.capabilities.collectAsState()
    val theme by graph.preferences.theme.collectAsState()
    LaunchedEffect(page) {
        store.load()
        if (page == SettingsPage.Notifications) devices.load()
    }
    val write =
        RegistryWrite { key, value, optimistic -> graph.appScope.launch { store.update(key, value, optimistic) } }
    SettingsPageFrame(stringResource(page.title), state.refusal, onBack) {
        RegistryPlaceholder(state.isLoaded || state.schema.isNotEmpty(), state.loadError) {
            graph.appScope.launch { store.load() }
        }
        when (page) {
            SettingsPage.Notifications ->
                NotificationsPage(
                    fields = state.fields(page.registryKeys),
                    reachesNoDevice = state.reachesNoDevice,
                    devices = devicesState,
                    pausedUntil = devices::pausedUntil,
                    onWrite = write,
                    onPause = { device, preset -> graph.appScope.launch { devices.pause(device, preset) } },
                    onResume = { device -> graph.appScope.launch { devices.resume(device) } },
                    thisPhone = { PushSettingsSection(graph, connection) },
                )
            SettingsPage.Appearance -> {
                val arranged =
                    if (SettingsState.APP_ORDER in state.schema) {
                        AppOrder.arrange(state.appOrder, AppRegistry.listed(capabilities))
                    } else {
                        null
                    }
                AppearancePage(
                    theme = theme,
                    onTheme = graph.preferences::setTheme,
                    arranged = arranged,
                    onMoveApp = { index, up ->
                        arranged?.let { graph.appScope.launch { store.setAppOrder(AppOrderEdit.move(it, index, up)) } }
                    },
                )
            }
        }
    }
}

/** The person's phones and browsers, read when the screen opens. */
@Composable
fun SignInsRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.signInsStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(Unit) { store.load() }
    SignInsScreen(
        state = state,
        onSignOut = { row -> graph.appScope.launch { store.revoke(row) } },
        onSignOutEverywhere = { graph.appScope.launch { store.signOutEverywhere() } },
        onBack = onBack,
    )
}
