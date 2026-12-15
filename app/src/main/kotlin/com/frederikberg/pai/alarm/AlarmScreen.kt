package com.frederikberg.pai.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Alarm
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.kit.alarm.AlarmUiState
import com.frederikberg.pai.ui.AppHeaderActions
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

object AlarmTags {
    const val ADD = "alarm-add"
    const val EMPTY = "alarm-empty"
    const val RINGING = "alarm-ringing"
    const val STOP = "alarm-stop"
    const val FULLSCREEN = "alarm-fullscreen"
    const val FULLSCREEN_ALLOW = "alarm-fullscreen-allow"
    const val SAVE = "alarm-save"
    const val NAME = "alarm-name"
    const val MODE_TIME = "alarm-mode-time"
    const val MODE_IN = "alarm-mode-in"
    const val IN_HOURS = "alarm-in-hours"
    const val IN_MINUTES = "alarm-in-minutes"
    const val IN_SECONDS = "alarm-in-seconds"

    fun row(id: String) = "alarm-row-$id"

    fun delete(id: String) = "alarm-delete-$id"
}

/**
 * The armed alarms with a `+` to arm another. A ring the screen could not stop by itself (offline)
 * is a card with a Stop button above them. [onSaveAt] and [onSaveIn] answer whether the alarm was
 * saved: the dialog closes then and keeps what was typed otherwise.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlarmScreen(
    state: AlarmUiState,
    now: Instant,
    zone: ZoneId,
    initialTime: LocalTime,
    onSaveAt: suspend (hour: Int, minute: Int, name: String) -> Boolean,
    onSaveIn: suspend (hours: Int, minutes: Int, seconds: Int, name: String) -> Boolean,
    onDelete: (Alarm) -> Unit,
    onStop: () -> Unit,
    onBack: () -> Unit,
    startAdding: Boolean = false,
    fullScreenAllowed: Boolean = true,
    onAllowFullScreen: () -> Unit = {},
) {
    var adding by rememberSaveable { mutableStateOf(startAdding) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_alarm)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    AppHeaderActions(
                        before = {
                            IconButton(onClick = { adding = true }, modifier = Modifier.testTag(AlarmTags.ADD)) {
                                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.places_alarm_new))
                            }
                        },
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!fullScreenAllowed) FullScreenCard(onAllowFullScreen)
            state.ringing.forEach { ring ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth().padding(16.dp).testTag(AlarmTags.RINGING),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("⏰ ${ring.name}", style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.places_alarm_ringing))
                        }
                        Button(onClick = onStop, modifier = Modifier.testTag(AlarmTags.STOP)) {
                            Text(stringResource(R.string.places_alarm_stop))
                        }
                    }
                }
            }
            when {
                !state.loaded -> Centered(stringResource(R.string.places_loading))
                state.alarms.isEmpty() -> Centered(stringResource(R.string.places_alarm_empty), AlarmTags.EMPTY)
                else ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(state.alarms, key = { it.id }) { alarm -> AlarmRow(alarm, now, zone, onDelete) }
                    }
            }
        }
    }
    if (adding) {
        NewAlarmDialog(initialTime, onSaveAt, onSaveIn) { adding = false }
    }
}

/** Android 14 and later lets the person decide whether an alarm may take over the locked screen. */
@Composable
private fun FullScreenCard(onAllow: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth().padding(16.dp).testTag(AlarmTags.FULLSCREEN)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.places_alarm_fullscreen_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.places_alarm_fullscreen_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onAllow, modifier = Modifier.testTag(AlarmTags.FULLSCREEN_ALLOW)) {
                Text(stringResource(R.string.places_alarm_fullscreen_allow))
            }
        }
    }
}

@Composable
private fun Centered(
    text: String,
    tag: String? = null,
) {
    Box(
        Modifier.fillMaxSize().padding(32.dp).then(if (tag != null) Modifier.testTag(tag) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun AlarmRow(
    alarm: Alarm,
    now: Instant,
    zone: ZoneId,
    onDelete: (Alarm) -> Unit,
) {
    val at = AlarmTime.parse(alarm.fireAt)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag(AlarmTags.row(alarm.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⏰ ${alarm.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Column(horizontalAlignment = Alignment.End) {
            Text(AlarmTime.clockText(at, zone), style = MaterialTheme.typography.titleMedium)
            Text(
                AlarmTime.dayLabel(at, now, zone),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = { onDelete(alarm) }, modifier = Modifier.testTag(AlarmTags.delete(alarm.id))) {
            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.places_alarm_delete, alarm.name))
        }
    }
}

/**
 * "At time" arms the next moment the clock shows the picked time; "In" arms a duration from the
 * moment Save is pressed. What was typed survives a rotation and a refused save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewAlarmDialog(
    initialTime: LocalTime,
    onSaveAt: suspend (Int, Int, String) -> Boolean,
    onSaveIn: suspend (Int, Int, Int, String) -> Boolean,
    onDismiss: () -> Unit,
) {
    var relative by rememberSaveable { mutableStateOf(false) }
    var hours by rememberSaveable { mutableStateOf("0") }
    var minutes by rememberSaveable { mutableStateOf("0") }
    var seconds by rememberSaveable { mutableStateOf("0") }
    var name by rememberSaveable { mutableStateOf("") }
    var saving by rememberSaveable { mutableStateOf(false) }
    val picker = rememberTimePickerState(initialTime.hour, initialTime.minute, is24Hour = true)
    val scope = rememberCoroutineScope()
    val durationOk =
        AlarmTime.relativeFireDate(
            hours.toIntOrNull() ?: -1,
            minutes.toIntOrNull() ?: -1,
            seconds.toIntOrNull() ?: -1,
            Instant.EPOCH,
        ) !=
            null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.places_alarm_new)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !relative,
                        onClick = { relative = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag(AlarmTags.MODE_TIME),
                    ) { Text(stringResource(R.string.places_alarm_at_time)) }
                    SegmentedButton(
                        selected = relative,
                        onClick = { relative = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag(AlarmTags.MODE_IN),
                    ) { Text(stringResource(R.string.places_alarm_in)) }
                }
                if (relative) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DurationField(hours, R.string.places_alarm_hours, AlarmTags.IN_HOURS) { hours = it }
                        DurationField(minutes, R.string.places_alarm_minutes, AlarmTags.IN_MINUTES) { minutes = it }
                        DurationField(seconds, R.string.places_alarm_seconds, AlarmTags.IN_SECONDS) { seconds = it }
                    }
                } else {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(picker) }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.places_alarm_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag(AlarmTags.NAME),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && (!relative || durationOk),
                modifier = Modifier.testTag(AlarmTags.SAVE),
                onClick = {
                    saving = true
                    scope.launch {
                        val saved =
                            if (relative) {
                                onSaveIn(hours.toInt(), minutes.toInt(), seconds.toInt(), name)
                            } else {
                                onSaveAt(picker.hour, picker.minute, name)
                            }
                        saving = false
                        if (saved) onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.places_alarm_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.places_alarm_cancel)) } },
    )
}

@Composable
private fun DurationField(
    value: String,
    label: Int,
    tag: String,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(2)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.width(88.dp).testTag(tag),
    )
}
