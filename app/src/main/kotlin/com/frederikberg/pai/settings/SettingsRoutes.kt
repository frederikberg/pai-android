package com.frederikberg.pai.settings

import android.content.Intent
import android.os.PowerManager
import android.provider.Settings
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.BuildConfig
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.dictation.recordings
import com.frederikberg.pai.e2e.EncryptionRoute
import com.frederikberg.pai.feedback.CrashRecorder
import com.frederikberg.pai.feedback.sendCrash
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.push.PushStatus
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.NotificationRows
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.settings.forDevice
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.playback.VoicesRoute
import com.frederikberg.pai.push.PushSettingsSection
import com.frederikberg.pai.ui.kit.PaiTime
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
    nav: AppNavigator,
) {
    val onBack = nav::back
    when (page) {
        SettingsPage.Location -> LocationSettingsRoute(graph, connection, onBack)
        SettingsPage.Voices -> VoicesRoute(graph, connection, onBack)
        SettingsPage.NewSessions -> NewSessionsRoute(graph, connection, onBack)
        SettingsPage.Devices -> DevicesRoute(graph, connection, onBack)
        SettingsPage.Encryption -> EncryptionRoute(graph, connection, onBack)
        SettingsPage.Help -> HelpRoute(graph, connection, onBack)
        SettingsPage.Appearance -> AppearanceRoute(graph, connection, onBack)
        SettingsPage.Notifications -> NotificationsRoute(graph, connection, onBack)
        SettingsPage.Microphone -> MicrophoneRoute(graph, connection, onBack)
        SettingsPage.History -> HistoryRoute(graph, connection, nav)
        SettingsPage.ThisPhone -> ThisPhoneRoute(graph, connection, onBack)
    }
}

@Composable
private fun NotificationsRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.settingsStore(connection) }
    val state by store.state.collectAsState()
    val devicesStore = remember(graph, connection) { graph.pushDevicesStore(connection) }
    val devices by devicesStore.state.collectAsState()
    val sleep = remember(graph, connection) { graph.sleepStore(connection) }
    val sleepState by sleep.state.collectAsState()
    var openDevice by rememberSaveable { mutableStateOf<String?>(null) }
    var openSleep by rememberSaveable { mutableStateOf(false) }
    val opened = devices.devices?.firstOrNull { it.id == openDevice }
    // Back from a device's page or from sleep mode returns to the Notifications page it was opened from.
    val inside = openDevice != null || openSleep
    val closeInside = {
        openDevice = null
        openSleep = false
    }
    val back = { if (inside) closeInside() else onBack() }
    BackHandler(enabled = inside) { closeInside() }
    LaunchedEffect(Unit) {
        store.load()
        devicesStore.load()
    }
    val title =
        if (openSleep) {
            stringResource(R.string.settings_sleep_switch)
        } else {
            opened?.name?.ifBlank { null } ?: stringResource(SettingsPage.Notifications.title)
        }
    SettingsPageFrame(title, state.refusal ?: devices.error, back) {
        if (!state.isLoaded && state.schema.isEmpty()) {
            LoadPlaceholder(state.loadError) { graph.appScope.launch { store.load() } }
        }
        val rows = NotificationRows.of(state, null)
        if (openDevice != null) {
            NotificationDevicePage(
                device = opened,
                pausedUntil = opened?.let(devicesStore::pausedUntil),
                ticks = opened?.let { NotificationRows.forDevice(rows, it) }.orEmpty(),
                onPause = { preset -> opened?.let { graph.appScope.launch { devicesStore.pause(it, preset) } } },
                onResume = { opened?.let { graph.appScope.launch { devicesStore.resume(it) } } },
                onTick = { tick, on ->
                    opened?.let { graph.appScope.launch { devicesStore.setTick(it, tick.row.kind.id, on) } }
                },
            )
            return@SettingsPageFrame
        }
        if (openSleep) {
            SleepSection(
                sleepState,
                SleepActions(
                    check = sleep::check,
                    enable = { window, pin -> graph.appScope.launch { sleep.enable(window, pin) } },
                    disable = { graph.appScope.launch { sleep.disable() } },
                    setWindow = { graph.appScope.launch { sleep.setWindow(it) } },
                    setPin = sleep::setPin,
                ),
            )
            return@SettingsPageFrame
        }
        val control = graph.push.control
        val phone by control.device.collectAsState()
        val status by control.status.collectAsState()
        LaunchedEffect(status) {
            if (status is PushStatus.Registered) {
                control.loadDevice()
                devicesStore.load()
                // This phone has a row on the server from now on, which may not know its sleep window yet.
                sleep.sync()
            }
        }
        val thisPhone = devices.devices?.firstOrNull { it.thisDevice }
        NotificationsPage(
            rows = NotificationRows.of(state, phone),
            phoneKnown = phone != null,
            onEverywhere = { row, on -> graph.appScope.launch { store.setSwitch(row.kind.everywhereKey, on) } },
            onPhoneTick = { row, on -> graph.appScope.launch { control.setMuted(row.kind.id, muted = !on) } },
            onMail = { row, on -> row.kind.mailKey?.let { graph.appScope.launch { store.setSwitch(it, on) } } },
            otherDevices = devices.others,
            pausedUntil = devicesStore::pausedUntil,
            onOpenDevice = { openDevice = it.id },
            sleepValue =
                if (sleepState.settings.enabled) {
                    val window = sleepState.settings.window
                    val context = LocalContext.current
                    stringResource(
                        R.string.settings_sleep_hours,
                        sleepClock(context, window.start),
                        sleepClock(context, window.end),
                    )
                } else {
                    stringResource(R.string.settings_sleep_off)
                },
            onOpenSleep = { openSleep = true },
            thisPhone = { PushSettingsSection(graph, connection) },
            pause = {
                if (thisPhone != null) {
                    PauseSection(
                        stringResource(R.string.settings_pause_this_phone),
                        stringResource(R.string.settings_pause_this_phone_intro),
                        devicesStore.pausedUntil(thisPhone),
                        onPause = { graph.appScope.launch { devicesStore.pause(thisPhone, it) } },
                        onResume = { graph.appScope.launch { devicesStore.resume(thisPhone) } },
                    )
                }
            },
        )
    }
}

@Composable
private fun AppearanceRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.settingsStore(connection) }
    val state by store.state.collectAsState()
    val capabilities by connection.me.capabilities.collectAsState()
    val theme by graph.preferences.theme.collectAsState()
    LaunchedEffect(Unit) { store.load() }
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
        refusal = state.refusal,
        onOrder = { graph.appScope.launch { store.setAppOrder(it) } },
        onBack = onBack,
    )
}

@Composable
private fun MicrophoneRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.settingsStore(connection) }
    val state by store.state.collectAsState()
    val phone = remember(graph) { graph.phoneMicrophone() }
    var chosen by remember { mutableStateOf(phone.chosen) }
    var ignoreSilence by remember { mutableStateOf(phone.ignoreSilence) }
    var inputs by remember { mutableStateOf(phone.inputs()) }
    // A headset plugged in while the page was away shows on coming back.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { inputs = phone.inputs() }
    LaunchedEffect(Unit) { store.load() }
    SettingsPageFrame(stringResource(SettingsPage.Microphone.title), state.refusal, onBack) {
        if (!state.isLoaded && state.schema.isEmpty()) {
            LoadPlaceholder(state.loadError) { graph.appScope.launch { store.load() } }
        }
        MicrophonePage(
            state = state,
            inputs = inputs,
            chosen = chosen,
            ignoreSilence = ignoreSilence,
            onInput = {
                phone.chosen = it
                chosen = it
            },
            onIgnoreSilence = {
                phone.ignoreSilence = it
                ignoreSilence = it
            },
            onWrite = { key, value -> graph.appScope.launch { store.update(key, value) } },
        )
    }
}

@Composable
private fun HistoryRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    val recordings by remember(connection) { graph.recordings(connection) }.recordings.collectAsState()
    val messages by remember(connection) { graph.composerHub(connection) }.sentMessages.messages.collectAsState()
    SettingsPageFrame(stringResource(SettingsPage.History.title), refusal = null, onBack = nav::back) {
        HistoryPage(
            recordings = recordings.size,
            messages = messages.size,
            onRecordings = { nav.open(Route.PastRecordings()) },
            onMessages = { nav.open(Route.PastMessages()) },
        )
    }
}

@Composable
private fun ThisPhoneRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val crash = remember { CrashRecorder.file(context.applicationContext).read() }
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var unrestricted by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        unrestricted = power.isIgnoringBatteryOptimizations(context.packageName)
    }
    SettingsPageFrame(stringResource(SettingsPage.ThisPhone.title), refusal = null, onBack = onBack) {
        ThisPhonePage(
            versionName = BuildConfig.VERSION_NAME,
            crash = crash,
            crashedAt = parseIsoInstant(crash?.at)?.let { PaiTime.moment(context, it) },
            unrestricted = unrestricted,
            onSendCrash = { graph.sendCrash(context, connection, it) },
            // The list of apps, not the direct question: that one needs a permission the store restricts.
            onBattery = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
        )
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
