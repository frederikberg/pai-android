package com.frederikberg.pai.alarm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Alarm
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.PaiTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** The Alarm screen wired to the connection's store; being on it stops a ring. [create] opens a new alarm. */
@Composable
fun AlarmRoute(
    graph: AppGraph,
    connection: Connection,
    create: Boolean,
    onRingSettings: () -> Unit,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.alarmStore(connection) }
    val state by store.state.collectAsState()
    DisposableEffect(store) {
        store.setViewing(true)
        onDispose { store.setViewing(false) }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            graph.notices.show(it)
            store.errorShown()
        }
    }
    val context = LocalContext.current
    var fullScreenAllowed by remember { mutableStateOf(AlarmRinging.canUseFullScreenIntent(context)) }
    // Back from the system page where the person decides.
    LifecycleResumeEffect(Unit) {
        fullScreenAllowed = AlarmRinging.canUseFullScreenIntent(context)
        onPauseOrDispose { }
    }
    // What rang is stopped once the list says nothing rings.
    LaunchedEffect(state.loaded, state.ringing.isEmpty()) {
        if (state.loaded && state.ringing.isEmpty()) AlarmRinging.cancel(context)
    }
    // The minutes until an alarm count down as text.
    val now by produceState(Instant.now()) {
        while (true) {
            delay(TICK_MS)
            value = Instant.now()
        }
    }
    var refreshing by remember { mutableStateOf(false) }
    // Only the link's first arrival opens the sheet, not a return to this entry.
    var created by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val deleted = stringResource(R.string.places_alarm_deleted)
    val undo = stringResource(R.string.places_alarm_undo)

    val resources = LocalResources.current

    fun said(alarm: Alarm) {
        val text =
            resources.getString(
                R.string.places_alarm_set,
                PaiTime.dayAndClock(context, AlarmTime.parse(alarm.fireAt)),
            )
        graph.notices.show(text, undo) { graph.appScope.launch { store.delete(alarm) } }
    }
    AlarmScreen(
        state = state,
        now = now,
        zone = ZoneId.systemDefault(),
        initialTime =
            LocalTime
                .now()
                .plusHours(1)
                .withSecond(0)
                .withNano(0),
        actions =
            AlarmActions(
                onSaveAt = { day, hour, minute, name ->
                    val armed =
                        if (day == null) {
                            store.addAt(hour, minute, name)
                        } else {
                            store.add(day.atTime(hour, minute).atZone(ZoneId.systemDefault()).toInstant(), name)
                        }
                    armed?.also(::said) != null
                },
                onSaveIn = { minutes, name ->
                    store.addIn(minutes / 60, minutes % 60, 0, name)?.also(::said) != null
                },
                onDelete = { alarm ->
                    store.delete(alarm).also { done ->
                        // The notice outlives this screen, so its Undo runs on the app's scope.
                        if (done) {
                            graph.notices.show(deleted, undo) { graph.appScope.launch { store.restore(alarm) } }
                        }
                    }
                },
                onStop = { scope.launch { store.dismissRinging() } },
                onRefresh = {
                    scope.launch {
                        refreshing = true
                        store.refresh()
                        refreshing = false
                    }
                },
                onRingSettings = onRingSettings,
                onAllowFullScreen = { AlarmRinging.fullScreenSettingsIntent(context)?.let(context::startActivity) },
                onBack = onBack,
            ),
        refreshing = refreshing,
        startAdding = create && !created,
        fullScreenAllowed = fullScreenAllowed,
    )
    LaunchedEffect(Unit) { created = true }
}

private const val TICK_MS = 10_000L
