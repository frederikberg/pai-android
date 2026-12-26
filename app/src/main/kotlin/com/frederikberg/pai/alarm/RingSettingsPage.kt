package com.frederikberg.pai.alarm

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SettingsState
import com.frederikberg.pai.settings.settingsStore
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

private const val DURATION = "alarm_ring_duration_s"
private const val INTERVAL = "alarm_ring_interval_s"

/** A few of the choices the web app offers; a value set elsewhere joins them. */
private val DURATIONS = listOf(30, 60, 180, 600)
private val INTERVALS = listOf(3, 5, 10, 30)

/** How long the person's alarms ring and how often they come back, kept on their account. */
@Composable
fun RingSettingsRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.settingsStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(store) { if (!state.isLoaded) store.load() }
    LaunchedEffect(state.refusal) {
        state.refusal?.let {
            graph.notices.show(it)
            store.clearRefusal()
        }
    }
    RingSettingsPage(
        duration = state.seconds(DURATION),
        interval = state.seconds(INTERVAL),
        onDuration = { graph.appScope.launch { store.update(DURATION, JsonPrimitive(it)) } },
        onInterval = { graph.appScope.launch { store.update(INTERVAL, JsonPrimitive(it)) } },
        onBack = onBack,
    )
}

private fun SettingsState.seconds(key: String): Int? =
    (person[key] as? JsonPrimitive)?.intOrNull ?: (schema[key]?.default as? JsonPrimitive)?.intOrNull

/** [duration] and [interval] are null until the server has said them. */
@Composable
fun RingSettingsPage(
    duration: Int?,
    interval: Int?,
    onDuration: (Int) -> Unit,
    onInterval: (Int) -> Unit,
    onBack: () -> Unit,
) {
    PaiScaffold(topBar = { PushedBar(stringResource(R.string.places_ring_title), onBack) }) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            if (duration == null || interval == null) {
                LoadingText()
            } else {
                Choices(R.string.places_ring_for, R.string.places_ring_for_help, DURATIONS, duration, onDuration)
                Choices(R.string.places_ring_every, R.string.places_ring_every_help, INTERVALS, interval, onInterval)
                Text(
                    stringResource(R.string.places_ring_note),
                    style = PaiType.body2,
                    color = PaiColors.current.on2,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun Choices(
    title: Int,
    help: Int,
    offered: List<Int>,
    current: Int,
    onPick: (Int) -> Unit,
) {
    SectionLabel(stringResource(title))
    Text(
        stringResource(help),
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
    )
    ChipRow {
        (offered + current).distinct().sorted().forEach { seconds ->
            PaiChip(
                if (seconds >= 60 && seconds % 60 == 0) {
                    stringResource(R.string.places_ring_minutes, seconds / 60)
                } else {
                    stringResource(R.string.places_ring_seconds, seconds)
                },
                selected = seconds == current,
                onClick = { onPick(seconds) },
            )
        }
    }
}
