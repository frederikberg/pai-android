package com.frederikberg.pai.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Alarm
import com.frederikberg.pai.contract.RingingAlarm
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.kit.alarm.AlarmUiState
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiFab
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object AlarmTags {
    const val ADD = "alarm-add"
    const val EMPTY = "alarm-empty"
    const val RINGING = "alarm-ringing"
    const val STOP = "alarm-stop"
    const val FULLSCREEN = "alarm-fullscreen"
    const val SAVE = "alarm-save"
    const val NAME = "alarm-name"
    const val MODE_TIME = "alarm-mode-time"
    const val MODE_IN = "alarm-mode-in"
    const val OTHER = "alarm-in-other"
    const val AMOUNT = "alarm-in-amount"

    fun row(id: String) = "alarm-row-$id"

    fun options(id: String) = "alarm-options-$id"

    fun minutes(minutes: Int) = "alarm-in-$minutes"
}

/** What the Alarm screen asks for. The two saves and the delete answer whether the server took it. */
data class AlarmActions(
    val onSaveAt: suspend (day: LocalDate?, hour: Int, minute: Int, name: String) -> Boolean,
    val onSaveIn: suspend (minutes: Int, name: String) -> Boolean,
    val onDelete: suspend (Alarm) -> Boolean,
    val onStop: () -> Unit,
    val onRefresh: () -> Unit,
    val onRingSettings: () -> Unit,
    val onAllowFullScreen: () -> Unit,
    val onBack: () -> Unit,
)

/**
 * The armed alarms, a card each, with a button to arm another. A ring the screen could not stop by itself
 * (offline) is a card with a Stop button above them. [startAdding] opens the sheet for a new one at once.
 */
@Composable
fun AlarmScreen(
    state: AlarmUiState,
    now: Instant,
    zone: ZoneId,
    initialTime: LocalTime,
    actions: AlarmActions,
    refreshing: Boolean = false,
    startAdding: Boolean = false,
    fullScreenAllowed: Boolean = true,
) {
    var adding by rememberSaveable { mutableStateOf(startAdding) }
    PaiScaffold(
        topBar = {
            FirstScreenBar(stringResource(R.string.app_alarm), onBack = actions.onBack) {
                AppHeaderActions(
                    after = {
                        MoreButton {
                            Item(
                                stringResource(R.string.places_alarm_ring_settings),
                                Sign.Settings.icon,
                            ) { actions.onRingSettings() }
                            ReportProblem()
                        }
                    },
                )
            }
        },
        fab = {
            PaiFab(
                PaiIcons.add,
                stringResource(R.string.places_alarm_new),
                { adding = true },
                Modifier.testTag(AlarmTags.ADD),
                text = stringResource(R.string.places_alarm_new),
            )
        },
        // The card of a ringing alarm stands in the list.
        showsStrip = false,
    ) { padding ->
        PaiRefresh(refreshing, actions.onRefresh) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding =
                    PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = padding.calculateBottomPadding() + 8.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!fullScreenAllowed) {
                    item(key = "fullscreen") {
                        NoticeCard(
                            stringResource(R.string.places_alarm_fullscreen_text),
                            Modifier.testTag(AlarmTags.FULLSCREEN),
                            title = stringResource(R.string.places_alarm_fullscreen_title),
                            icon = Sign.Alarm.icon,
                            action =
                                NoticeAction(
                                    stringResource(R.string.places_alarm_fullscreen_allow),
                                    actions.onAllowFullScreen,
                                ),
                        )
                    }
                }
                items(state.ringing, key = { "ring-${it.id}" }) { RingCard(it, actions.onStop) }
                if (!state.loaded) {
                    item(key = "loading") { LoadingText() }
                } else if (state.alarms.isEmpty() && state.ringing.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            Sign.Alarm.icon,
                            stringResource(R.string.places_alarm_empty_title),
                            stringResource(R.string.places_alarm_empty),
                            Modifier.testTag(AlarmTags.EMPTY),
                            hue = PaiHue.Amber,
                            action = NoticeAction(stringResource(R.string.places_alarm_new)) { adding = true },
                        )
                    }
                }
                items(state.alarms, key = { it.id }) { AlarmCard(it, now, zone, actions.onDelete) }
            }
        }
    }
    if (adding) {
        NewAlarmSheet(initialTime, now, zone, actions.onSaveAt, actions.onSaveIn) { adding = false }
    }
}

@Composable
private fun RingCard(
    ring: RingingAlarm,
    onStop: () -> Unit,
) {
    val colors = PaiColors.current.red
    Row(
        Modifier
            .fillMaxWidth()
            .clip(PaiShapes.card)
            .background(colors.container)
            .padding(16.dp)
            .testTag(AlarmTags.RINGING),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(ring.name, style = PaiType.title, color = colors.text)
            Text(stringResource(R.string.places_alarm_ringing), style = PaiType.body2, color = colors.text)
        }
        PaiButton(stringResource(R.string.places_alarm_stop), onStop, Modifier.testTag(AlarmTags.STOP))
    }
}

@Composable
private fun AlarmCard(
    alarm: Alarm,
    now: Instant,
    zone: ZoneId,
    onDelete: suspend (Alarm) -> Boolean,
) {
    val context = LocalContext.current
    val at = AlarmTime.parse(alarm.fireAt)
    val time = PaiTime.clock(context, at, zone)
    val day = PaiTime.day(context, at.atZone(zone).toLocalDate(), now.atZone(zone).toLocalDate())
    // Rounded up: "in 1 min" until the minute it rings.
    val seconds = Duration.between(now, at).seconds
    val soon = (seconds + 59) / 60
    val named =
        if (seconds > 0 && soon < 60) {
            stringResource(
                R.string.places_alarm_line,
                stringResource(R.string.places_alarm_in_minutes, soon),
                alarm.name,
            )
        } else {
            alarm.name
        }
    val line = stringResource(R.string.places_alarm_line, day, named)
    val scope = rememberCoroutineScope()
    val swipe = rememberSwipeToDismissBoxState()

    suspend fun delete() {
        if (!onDelete(alarm)) swipe.reset()
    }
    LaunchedEffect(swipe.settledValue) {
        if (swipe.settledValue == SwipeToDismissBoxValue.EndToStart) delete()
    }
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(PaiShapes.card)
                    .background(PaiColors.current.red.container)
                    .padding(24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) { PaiIcon(PaiIcons.delete, null, tint = PaiColors.current.red.text) }
        },
    ) {
        PaiCard(Modifier.testTag(AlarmTags.row(alarm.id))) {
            Row(Modifier.padding(start = 20.dp, top = 12.dp, bottom = 14.dp, end = 4.dp)) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                    Text(time, style = PaiType.display.copy(fontFeatureSettings = "tnum"), color = PaiColors.current.on)
                    Text(line, style = PaiType.body2, color = PaiColors.current.on2)
                }
                val options = stringResource(R.string.places_alarm_options, time, alarm.name)
                MoreButton(Modifier.testTag(AlarmTags.options(alarm.id)).semantics { contentDescription = options }) {
                    Item(stringResource(R.string.places_alarm_delete), PaiIcons.delete, danger = true) {
                        scope.launch { delete() }
                    }
                }
            }
        }
    }
}
