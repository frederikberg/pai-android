package com.frederikberg.pai.alarm

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** The Alarm screen wired to the connection's store; being on it stops a ring. */
@Composable
fun AlarmRoute(
    graph: AppGraph,
    connection: Connection,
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
    val scope = rememberCoroutineScope()
    val deleted = stringResource(R.string.places_alarm_deleted)
    val undo = stringResource(R.string.places_alarm_undo)
    AlarmScreen(
        state = state,
        now = Instant.now(),
        zone = ZoneId.systemDefault(),
        initialTime =
            LocalTime
                .now()
                .plusHours(1)
                .withSecond(0)
                .withNano(0),
        onSaveAt = store::addAt,
        onSaveIn = store::addIn,
        onDelete = { alarm ->
            // The notice outlives this screen, so its Undo runs on the app's scope; a refused delete says so instead.
            graph.appScope.launch {
                if (!store.delete(alarm)) return@launch
                graph.notices.show(deleted, undo) { graph.appScope.launch { store.restore(alarm) } }
            }
        },
        onStop = { scope.launch { store.dismissRinging() } },
        onBack = onBack,
        fullScreenAllowed = fullScreenAllowed,
        onAllowFullScreen = { AlarmRinging.fullScreenSettingsIntent(context)?.let(context::startActivity) },
    )
}
