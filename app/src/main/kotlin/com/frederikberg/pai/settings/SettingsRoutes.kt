package com.frederikberg.pai.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.push.PushStatus
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.AppOrderEdit
import com.frederikberg.pai.kit.settings.NotificationRows
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.playback.VoicesRoute
import com.frederikberg.pai.push.PushSettingsSection
import com.frederikberg.pai.weather.LocationSettingsRoute
import kotlinx.coroutines.launch

/**
 * One page of a person's settings wired to the connection. Writes run in the app's own scope, so a
 * switch pressed just before leaving the page still reaches the server and is put back only if the
 * server refuses it.
 */
@Composable
fun SettingsPageRoute(
    graph: AppGraph,
    connection: Connection,
    page: SettingsPage,
    onBack: () -> Unit,
) {
    if (page == SettingsPage.Location) {
        LocationSettingsRoute(graph, connection, onBack)
        return
    }
    if (page == SettingsPage.Voices) {
        VoicesRoute(graph, connection, onBack)
        return
    }
    val store = remember(graph, connection) { graph.settingsStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(page) { store.load() }
    SettingsPageFrame(stringResource(page.title), state.refusal, onBack) {
        if (!state.isLoaded && state.schema.isEmpty()) {
            LoadPlaceholder(state.loadError) { graph.appScope.launch { store.load() } }
        }
        when (page) {
            SettingsPage.Notifications -> {
                val control = graph.push.control
                val phone by control.device.collectAsState()
                val status by control.status.collectAsState()
                LaunchedEffect(status) { if (status is PushStatus.Registered) control.loadDevice() }
                NotificationsPage(
                    rows = NotificationRows.of(state, phone),
                    phoneKnown = phone != null,
                    onEverywhere = { row, on -> graph.appScope.launch { store.setSwitch(row.kind.everywhereKey, on) } },
                    onPhoneTick = { row, on -> graph.appScope.launch { control.setMuted(row.kind.id, muted = !on) } },
                    onMail = { row, on -> row.kind.mailKey?.let { graph.appScope.launch { store.setSwitch(it, on) } } },
                    thisPhone = { PushSettingsSection(graph, connection) },
                )
            }
            SettingsPage.Appearance -> {
                val capabilities by connection.me.capabilities.collectAsState()
                val theme by graph.preferences.theme.collectAsState()
                val arranged =
                    if (state.isLoaded || state.appOrder.isNotEmpty()) {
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
            SettingsPage.Location, SettingsPage.Voices -> Unit
        }
    }
}
