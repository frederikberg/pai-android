package com.frederikberg.pai.sessions

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.sessions.TimeWindow
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** The window's name as its chip reads it. */
@Composable
fun windowLabel(window: TimeWindow): String =
    when (window) {
        is TimeWindow.Named ->
            stringResource(
                when (window.preset) {
                    TimeWindow.Preset.Today -> R.string.sessions_window_today
                    TimeWindow.Preset.SinceYesterday -> R.string.sessions_window_since_yesterday
                    TimeWindow.Preset.Last7Days -> R.string.sessions_window_last_7_days
                    TimeWindow.Preset.Last30Days -> R.string.sessions_window_last_30_days
                },
            )
        is TimeWindow.Custom -> {
            val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            "${format.format(window.from)} – ${format.format(window.to)}"
        }
    }

/** Picks which sessions the search looks at by when they were last active: a named window or two days. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WindowMenu(
    window: TimeWindow?,
    onWindow: (TimeWindow?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag(SessionsTags.WINDOW)) {
            Icon(
                Icons.Filled.DateRange,
                stringResource(R.string.sessions_window),
                tint =
                    if (window !=
                        null
                    ) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val choose = { choice: TimeWindow? ->
                open = false
                onWindow(choice)
            }
            Item(R.string.sessions_window_any, "any") { choose(null) }
            TimeWindow.Preset.entries.forEach { preset ->
                val label =
                    when (preset) {
                        TimeWindow.Preset.Today -> R.string.sessions_window_today
                        TimeWindow.Preset.SinceYesterday -> R.string.sessions_window_since_yesterday
                        TimeWindow.Preset.Last7Days -> R.string.sessions_window_last_7_days
                        TimeWindow.Preset.Last30Days -> R.string.sessions_window_last_30_days
                    }
                Item(label, preset.name) { choose(TimeWindow.Named(preset)) }
            }
            Item(R.string.sessions_window_pick_days, "custom") {
                open = false
                picking = true
            }
        }
    }
    if (picking) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val from = state.selectedStartDateMillis ?: return@TextButton
                        val to = state.selectedEndDateMillis ?: from
                        picking = false
                        onWindow(TimeWindow.Custom(day(from), day(to)))
                    },
                ) { Text(stringResource(R.string.sessions_window_apply)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { picking = false },
                ) { Text(stringResource(R.string.sessions_cancel)) }
            },
        ) {
            DateRangePicker(state)
        }
    }
}

@Composable
private fun Item(
    label: Int,
    name: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = onClick,
        modifier = Modifier.testTag(SessionsTags.window(name)),
    )
}

/** The date picker answers in milliseconds at midnight UTC of the picked day. */
private fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
