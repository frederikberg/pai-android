package com.frederikberg.pai.sessions

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.sessions.TimeWindow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import java.time.Instant
import java.time.ZoneOffset

private fun presetWords(preset: TimeWindow.Preset) =
    when (preset) {
        TimeWindow.Preset.Today -> R.string.sessions_window_today
        TimeWindow.Preset.SinceYesterday -> R.string.sessions_window_since_yesterday
        TimeWindow.Preset.Last7Days -> R.string.sessions_window_last_7_days
        TimeWindow.Preset.Last30Days -> R.string.sessions_window_last_30_days
    }

/** The window's name as its chip reads it. */
@Composable
fun windowLabel(window: TimeWindow): String =
    when (window) {
        is TimeWindow.Named -> stringResource(presetWords(window.preset))
        is TimeWindow.Custom -> {
            "${PaiTime.date(window.from)} – ${PaiTime.date(window.to)}"
        }
    }

/** Which sessions the list is narrowed to: whether closed ones show, whether hidden ones do, and when they were last active. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionFiltersSheet(
    hideClosed: Boolean,
    showHidden: Boolean,
    window: TimeWindow?,
    onHideClosed: (Boolean) -> Unit,
    onShowHidden: (Boolean) -> Unit,
    onWindow: (TimeWindow?) -> Unit,
    onDismiss: () -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    PaiSheet(onDismiss, title = stringResource(R.string.sessions_filters)) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            PaiSwitchRow(
                stringResource(R.string.sessions_hide_closed),
                hideClosed,
                onHideClosed,
                Modifier.testTag(SessionsTags.HIDE_CLOSED),
            )
            PaiSwitchRow(
                stringResource(R.string.sessions_show_hidden),
                showHidden,
                onShowHidden,
                Modifier.testTag(SessionsTags.SHOW_HIDDEN),
                leading = { PaiIcon(Sign.HideSession.icon, null) },
            )
        }
        SectionLabel(stringResource(R.string.sessions_time))
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            Choice(stringResource(R.string.sessions_window_any), window == null, "any") {
                sheet.close { onWindow(null) }
            }
            TimeWindow.Preset.entries.forEach { preset ->
                val chosen = window == TimeWindow.Named(preset)
                Choice(stringResource(presetWords(preset)), chosen, preset.name) {
                    sheet.close { onWindow(TimeWindow.Named(preset)) }
                }
            }
            val custom = window as? TimeWindow.Custom
            Choice(
                custom?.let { windowLabel(it) } ?: stringResource(R.string.sessions_window_pick_days),
                custom != null,
                "custom",
            ) { picking = true }
        }
    }
    if (picking) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                PaiButton(
                    stringResource(R.string.sessions_window_apply),
                    {
                        state.selectedStartDateMillis?.let { from ->
                            picking = false
                            onWindow(TimeWindow.Custom(day(from), day(state.selectedEndDateMillis ?: from)))
                            onDismiss()
                        }
                    },
                    style = PaiButtonStyle.Text,
                    enabled = state.selectedStartDateMillis != null,
                )
            },
            dismissButton = {
                PaiButton(stringResource(R.string.sessions_cancel), { picking = false }, style = PaiButtonStyle.Text)
            },
        ) { DateRangePicker(state) }
    }
}

@Composable
private fun Choice(
    words: String,
    selected: Boolean,
    name: String,
    onClick: () -> Unit,
) = PaiRow(
    title = words,
    trailing = { PaiRadio(selected) },
    modifier = Modifier.testTag(SessionsTags.window(name)),
    onClick = onClick,
)

/** The date picker answers in milliseconds at midnight UTC of the picked day. */
private fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
