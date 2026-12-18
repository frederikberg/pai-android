package com.frederikberg.pai.settings

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.e2e.EncryptionRoute
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.push.PushStatus
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.AppOrderEdit
import com.frederikberg.pai.kit.settings.NotificationRows
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.settings.forDevice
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
    if (page == SettingsPage.Devices) {
        DevicesRoute(graph, connection, onBack)
        return
    }
    if (page == SettingsPage.Encryption) {
        EncryptionRoute(graph, connection, onBack)
        return
    }
    if (page == SettingsPage.Help) {
        HelpRoute(graph, connection, onBack)
        return
    }
    val store = remember(graph, connection) { graph.settingsStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(page) { store.load() }
    val devicesStore = remember(graph, connection) { graph.pushDevicesStore(connection) }
    val devices by devicesStore.state.collectAsState()
    var openDevice by rememberSaveable { mutableStateOf<String?>(null) }
    val opened = devices.devices?.firstOrNull { it.id == openDevice }
    val showsDevice = page == SettingsPage.Notifications && openDevice != null
    // Back from a device's own page returns to the Notifications page it was opened from.
    BackHandler(enabled = showsDevice) { openDevice = null }
    LaunchedEffect(page) { if (page == SettingsPage.Notifications) devicesStore.load() }
    val title =
        if (showsDevice) {
            opened?.name?.ifBlank {
                null
            } ?: stringResource(page.title)
        } else {
            stringResource(page.title)
        }
    SettingsPageFrame(title, state.refusal ?: devices.error.takeIf { page == SettingsPage.Notifications }, {
        if (showsDevice) {
            openDevice =
                null
        } else {
            onBack()
        }
    }) {
        if (!state.isLoaded && state.schema.isEmpty()) {
            LoadPlaceholder(state.loadError) { graph.appScope.launch { store.load() } }
        }
        when (page) {
            SettingsPage.Notifications -> {
                val rows = NotificationRows.of(state, null)
                if (showsDevice) {
                    NotificationDevicePage(
                        device = opened,
                        pausedUntil = opened?.let(devicesStore::pausedUntil),
                        ticks = opened?.let { NotificationRows.forDevice(rows, it) }.orEmpty(),
                        onPause = { preset ->
                            opened?.let { graph.appScope.launch { devicesStore.pause(it, preset) } }
                        },
                        onResume = { opened?.let { graph.appScope.launch { devicesStore.resume(it) } } },
                        onTick = { tick, on ->
                            opened?.let { graph.appScope.launch { devicesStore.setTick(it, tick.row.kind.id, on) } }
                        },
                    )
                    return@SettingsPageFrame
                }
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
                    otherDevices = devices.others,
                    pausedUntil = devicesStore::pausedUntil,
                    onOpenDevice = { openDevice = it.id },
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
            SettingsPage.Location,
            SettingsPage.Voices,
            SettingsPage.Devices,
            SettingsPage.Encryption,
            SettingsPage.Help,
            -> Unit
        }
    }
}

/**
 * The person's signed-in phones and browsers and, for a person who has the Alarm app, their watch
 * keys. Writes run in the app's own scope, so one made just before leaving the page still lands.
 */
@Composable
private fun DevicesRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val signIns = remember(graph, connection) { graph.signInsStore(connection) }
    val keys = remember(graph, connection) { graph.watchKeysStore(connection) }
    val capabilities by connection.me.capabilities.collectAsState()
    val signInsState by signIns.state.collectAsState()
    val keysState by keys.state.collectAsState()
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(Unit) { signIns.load() }
    LaunchedEffect(capabilities.canOpenAlarm) { if (capabilities.canOpenAlarm) keys.load() }
    SettingsPageFrame(stringResource(SettingsPage.Devices.title), refusal = null, onBack = onBack) {
        DevicesPage(
            signIns = signInsState,
            keys = keysState.takeIf { capabilities.canOpenAlarm },
            onSignOut = { graph.appScope.launch { signIns.revoke(it) } },
            onSignOutEverywhere = { graph.appScope.launch { signIns.signOutEverywhere() } },
            onCreateKey = { graph.appScope.launch { keys.create(it) } },
            onRevokeKey = { graph.appScope.launch { keys.revoke(it) } },
            onCopyKey = { clipboard.setText(AnnotatedString(it)) },
            onKeySeen = keys::acknowledgeCreated,
        )
    }
}
