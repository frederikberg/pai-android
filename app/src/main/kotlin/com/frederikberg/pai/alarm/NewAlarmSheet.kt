package com.frederikberg.pai.alarm

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PaiTimeInput
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

private val QUICK_MINUTES = listOf(5, 10, 15, 20, 30, 45, 60, 120)

/** The server takes an alarm at most this many days ahead. */
private const val FURTHEST_DAYS = 7L

/** As far as "In a while" reaches: the server's durations stay under a day. */
private const val LONGEST_MINUTES = 24 * 60 - 1

/**
 * A new alarm: at a time of a day, or in a while. Without a chosen day the time means its next occurrence. What was
 * typed survives a rotation and a refused save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NewAlarmSheet(
    initialTime: LocalTime,
    now: Instant,
    zone: ZoneId,
    onSaveAt: suspend (LocalDate?, Int, Int, String) -> Boolean,
    onSaveIn: suspend (Int, String) -> Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val today = now.atZone(zone).toLocalDate()
    var relative by rememberSaveable { mutableStateOf(false) }
    var clockFace by rememberSaveable { mutableStateOf(false) }
    // Days from today of the chosen day; null while the person chose none.
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    var pickingDay by rememberSaveable { mutableStateOf(false) }
    var minutes by rememberSaveable { mutableStateOf<Int?>(10) }
    var amount by rememberSaveable { mutableStateOf("") }
    var inHours by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var saving by rememberSaveable { mutableStateOf(false) }
    val picker =
        rememberTimePickerState(initialTime.hour, initialTime.minute, is24Hour = DateFormat.is24HourFormat(context))
    val scope = rememberCoroutineScope()

    val picked = LocalTime.of(picker.hour, picker.minute)
    val nextDay =
        if (today
                .atTime(picked)
                .atZone(zone)
                .toInstant()
                .isAfter(now)
        ) {
            0L
        } else {
            1L
        }
    val day = chosen ?: nextDay
    val passed = !relative && day < nextDay
    val wait =
        minutes ?: amount.toIntOrNull()?.let { if (inHours) it * 60 else it }?.takeIf { it in 1..LONGEST_MINUTES }
    val ready = if (relative) wait != null else !passed

    PaiSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.places_alarm_new),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.places_alarm_save),
                {
                    saving = true
                    scope.launch {
                        val saved =
                            if (relative) {
                                onSaveIn(wait!!, name)
                            } else {
                                onSaveAt(chosen?.let(today::plusDays), picker.hour, picker.minute, name)
                            }
                        saving = false
                        if (saved) sheet.close()
                    }
                },
                Modifier.fillMaxWidth().testTag(AlarmTags.SAVE),
                enabled = ready && !saving,
            )
        },
    ) {
        ChipRow {
            PaiChip(
                stringResource(R.string.places_alarm_at_time),
                Modifier.testTag(AlarmTags.MODE_TIME),
                selected = !relative,
                onClick = { relative = false },
            )
            PaiChip(
                stringResource(R.string.places_alarm_in),
                Modifier.testTag(AlarmTags.MODE_IN),
                selected = relative,
                onClick = { relative = true },
            )
        }
        if (relative) {
            ChipRow(Modifier.padding(top = 12.dp)) {
                QUICK_MINUTES.forEach { quick ->
                    PaiChip(
                        if (quick < 60) {
                            stringResource(R.string.places_alarm_minutes_chip, quick)
                        } else {
                            stringResource(R.string.places_alarm_hours_chip, quick / 60)
                        },
                        Modifier.testTag(AlarmTags.minutes(quick)),
                        selected = minutes == quick,
                        onClick = { minutes = quick },
                    )
                }
                PaiChip(
                    stringResource(R.string.places_alarm_other),
                    Modifier.testTag(AlarmTags.OTHER),
                    selected = minutes == null,
                    onClick = { minutes = null },
                )
            }
            if (minutes == null) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    PaiField(
                        value = amount,
                        onValueChange = { amount = it.filter(Char::isDigit).take(4) },
                        placeholder = stringResource(R.string.places_alarm_amount),
                        modifier = Modifier.testTag(AlarmTags.AMOUNT),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                ChipRow {
                    PaiChip(
                        stringResource(R.string.places_alarm_unit_min),
                        selected = !inHours,
                        onClick = { inHours = false },
                    )
                    PaiChip(
                        stringResource(R.string.places_alarm_unit_h),
                        selected = inHours,
                        onClick = { inHours = true },
                    )
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (clockFace) TimePicker(picker) else PaiTimeInput(picker)
                PaiButton(
                    stringResource(if (clockFace) R.string.places_alarm_keyboard else R.string.places_alarm_clock_face),
                    { clockFace = !clockFace },
                    style = PaiButtonStyle.Text,
                )
            }
            ChipRow {
                PaiChip(stringResource(R.string.places_alarm_today), selected = day == 0L, onClick = { chosen = 0 })
                PaiChip(stringResource(R.string.places_alarm_tomorrow), selected = day == 1L, onClick = { chosen = 1 })
                PaiChip(
                    if (day > 1) {
                        PaiTime.day(context, today.plusDays(day), today)
                    } else {
                        stringResource(R.string.places_alarm_pick_day)
                    },
                    selected = day > 1,
                    dropdown = true,
                    onClick = { pickingDay = true },
                )
            }
            if (passed) {
                Text(
                    stringResource(R.string.places_alarm_passed),
                    style = PaiType.body2,
                    color = PaiColors.current.red.text,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PaiField(
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.places_alarm_name_hint),
                label = stringResource(R.string.places_alarm_name),
                modifier = Modifier.testTag(AlarmTags.NAME),
            )
        }
    }

    if (pickingDay) {
        val dates =
            rememberDatePickerState(
                initialSelectedDateMillis = today.plusDays(day).utcMillis(),
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                            utcTimeMillis in today.utcMillis()..today.plusDays(FURTHEST_DAYS - 1).utcMillis()
                    },
            )
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            confirmButton = {
                PaiButton(
                    stringResource(R.string.places_alarm_pick_day_ok),
                    {
                        dates.selectedDateMillis?.let { millis ->
                            chosen = millis / MILLIS_PER_DAY - today.toEpochDay()
                        }
                        pickingDay = false
                    },
                    style = PaiButtonStyle.Text,
                )
            },
            dismissButton = {
                PaiButton(
                    stringResource(R.string.places_alarm_cancel),
                    { pickingDay = false },
                    style = PaiButtonStyle.Text,
                )
            },
        ) { DatePicker(dates) }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

private fun LocalDate.at(
    time: LocalTime,
    zone: ZoneId,
): Instant = atTime(time).atZone(zone).toInstant()

/** The date picker names a day by its midnight in UTC. */
private fun LocalDate.utcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
