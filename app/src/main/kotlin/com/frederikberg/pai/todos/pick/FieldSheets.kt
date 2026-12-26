package com.frederikberg.pai.todos.pick

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoDeadline
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoRepeat
import com.frederikberg.pai.kit.todos.TodoRepeats
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.ring
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.pickedDay
import com.frederikberg.pai.ui.kit.pickerMillis
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields

/** One month of days on a sheet; only days up to [last] can be chosen when it is given. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun rememberMonth(
    day: LocalDate,
    last: LocalDate? = null,
) = rememberDatePickerState(
    initialSelectedDateMillis = day.pickerMillis(),
    selectableDates =
        remember(last) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = last == null || utcTimeMillis.pickedDay() <= last

                override fun isSelectableYear(year: Int) = last == null || year <= last.year
            }
        },
)

/** The day a todo is owed, and from when on it shows in Today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeadlineSheet(
    value: TodoDeadline?,
    today: LocalDate,
    onDone: (TodoDeadline?) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val start = value?.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val month = rememberMonth(start ?: today)
    var lead by rememberSaveable { mutableStateOf(value?.leadDays) }
    PaiSheet(
        onClose,
        title = stringResource(R.string.todos_one_deadline),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.todos_pick_done),
                {
                    val day = month.selectedDateMillis?.pickedDay() ?: today
                    sheet.close { onDone(TodoDeadline(day.toString(), lead)) }
                },
                Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
            )
        },
    ) { sheet ->
        if (value != null) {
            ChipRow { PaiChip(stringResource(R.string.todos_no_deadline)) { sheet.close { onDone(null) } } }
        }
        DatePicker(
            month,
            title = null,
            headline = null,
            showModeToggle = false,
            colors = DatePickerDefaults.colors(containerColor = PaiColors.current.card),
        )
        SectionLabel(stringResource(R.string.todos_lead))
        ChipRow {
            (LEADS + listOfNotNull(value?.leadDays)).distinct().forEach { days ->
                val words =
                    when (days) {
                        null -> stringResource(R.string.todos_lead_usual)
                        0 -> stringResource(R.string.todos_lead_day)
                        else -> stringResource(R.string.todos_lead_before, TodoWords.span(context, days * DAY_MINUTES))
                    }
                PaiChip(words, selected = lead == days) { lead = days }
            }
        }
    }
}

private val LEADS = listOf(null, 0, 3, 7, 14)
private const val DAY_MINUTES = 1440

/** A day gone by, or today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastDaySheet(
    title: String,
    today: LocalDate,
    onDone: (LocalDate) -> Unit,
    onClose: () -> Unit,
) {
    val month = rememberMonth(today.minusDays(1), last = today)
    PaiSheet(
        onClose,
        title = title,
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.todos_pick_done),
                { month.selectedDateMillis?.pickedDay()?.let { day -> sheet.close { onDone(day) } } },
                Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
                enabled = month.selectedDateMillis != null,
            )
        },
    ) {
        DatePicker(
            month,
            title = null,
            headline = null,
            showModeToggle = false,
            colors = DatePickerDefaults.colors(containerColor = PaiColors.current.card),
        )
    }
}

/** How soon the person means to get to it. */
@Composable
fun HorizonSheet(
    value: TodoHorizon,
    onPick: (TodoHorizon) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    PaiSheet(onClose, title = stringResource(R.string.todos_one_horizon)) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            HORIZONS.forEach { (horizon, hint) ->
                PaiRow(
                    TodoWords.horizon(context, horizon),
                    leading = { PaiIcon(PaiIcons.radioButtonUnchecked, null, tint = horizon.ring) },
                    second = stringResource(hint),
                    trailing = { PaiRadio(horizon == value) },
                    onClick = { sheet.close { onPick(horizon) } },
                )
            }
        }
    }
}

private val HORIZONS =
    listOf(
        TodoHorizon.Now to R.string.todos_horizon_next_hint,
        TodoHorizon.Week to R.string.todos_horizon_week_hint,
        TodoHorizon.Soon to R.string.todos_horizon_soon_hint,
        TodoHorizon.Whenever to R.string.todos_horizon_whenever_hint,
    )

/**
 * How a todo comes back: the usual rules with one press, or a rule put together. [day] is the day it is planned for,
 * which the offered rules speak of. [onSkip] passes over this round, for a todo that repeats.
 */
@Composable
fun RepeatSheet(
    value: TodoRepeat?,
    day: LocalDate,
    onDone: (TodoRepeat?) -> Unit,
    onClose: () -> Unit,
    onSkip: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val usual =
        remember(day) {
            listOf(
                TodoRepeat(1, "day"),
                TodoRepeats.onWeekdays(TodoRepeat(1, "week"), listOf(day.dayOfWeek)),
                TodoRepeats.onWeekdays(TodoRepeat(2, "week"), listOf(day.dayOfWeek)),
                TodoRepeat(1, "month"),
                TodoRepeat(1, "year"),
            )
        }
    var own by rememberSaveable { mutableStateOf(value != null && usual.none { it.sameAs(value, day) }) }
    var every by rememberSaveable { mutableIntStateOf(value?.every ?: 3) }
    var unit by rememberSaveable { mutableStateOf(value?.unit ?: "day") }
    var mode by rememberSaveable { mutableStateOf(value?.mode ?: TodoRepeats.SCHEDULE) }
    var weekdays by rememberSaveable { mutableStateOf(value?.weekdaysOn(day).orEmpty().map { it.value }) }
    var pass by rememberSaveable { mutableStateOf(value?.skipMissed ?: false) }
    PaiSheet(
        onClose,
        title = stringResource(R.string.todos_one_repeat),
        footer =
            if (!own) {
                null
            } else {
                { sheet ->
                    PaiButton(
                        stringResource(R.string.todos_pick_done),
                        {
                            val base = TodoRepeats.inUnit(value ?: TodoRepeat(), unit)
                            val rule = base.copy(every = every, mode = mode, skipMissed = pass)
                            val chosen =
                                if (unit == "week") TodoRepeats.onWeekdays(rule, weekdays.map(DayOfWeek::of)) else rule
                            sheet.close { onDone(chosen) }
                        },
                        Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
                    )
                }
            },
    ) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            PaiRow(
                stringResource(R.string.todos_one_never),
                trailing = { PaiRadio(value == null && !own) },
                onClick = { sheet.close { onDone(null) } },
            )
            usual.forEach { rule ->
                PaiRow(
                    TodoWords.repeat(context, rule),
                    trailing = { PaiRadio(!own && value != null && rule.sameAs(value, day)) },
                    onClick = { sheet.close { onDone(rule) } },
                )
            }
            PaiRow(
                stringResource(R.string.todos_repeat_other),
                Modifier.testTag(TodosTags.REPEAT_OWN),
                trailing = { PaiRadio(own) },
                onClick = { own = true },
            )
        }
        if (own) {
            SectionLabel(stringResource(R.string.todos_repeat_every))
            Row(
                Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PaiIconButton(
                    R.drawable.ic_remove,
                    stringResource(R.string.todos_repeat_fewer),
                    { every-- },
                    enabled = every > 1,
                )
                Text("$every", style = PaiType.title, color = PaiColors.current.on)
                PaiIconButton(
                    PaiIcons.add,
                    stringResource(R.string.todos_repeat_more),
                    { every++ },
                    enabled = every < MOST,
                )
            }
            ChipRow {
                UNITS.forEach { (key, words) ->
                    PaiChip(pluralStringResource(words, every), selected = unit == key) { unit = key }
                }
            }
            if (unit == "week" && mode == TodoRepeats.SCHEDULE) {
                SectionLabel(stringResource(R.string.todos_repeat_on))
                ChipRow {
                    val first = WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek
                    (0L..6L).map(first::plus).forEach { weekday ->
                        PaiChip(TodoWords.weekday(weekday), selected = weekday.value in weekdays) {
                            weekdays =
                                if (weekday.value in weekdays) weekdays - weekday.value else weekdays + weekday.value
                        }
                    }
                }
            }
            SectionLabel(stringResource(R.string.todos_repeat_from))
            ChipRow {
                PaiChip(
                    stringResource(R.string.todos_repeat_from_date),
                    selected = mode == TodoRepeats.SCHEDULE,
                ) { mode = TodoRepeats.SCHEDULE }
                PaiChip(
                    stringResource(R.string.todos_repeat_from_done),
                    selected = mode == TodoRepeats.AFTER_DONE,
                ) { mode = TodoRepeats.AFTER_DONE }
            }
            PaiGroup(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                PaiSwitchRow(
                    stringResource(R.string.todos_repeat_pass),
                    pass,
                    { pass = it },
                    second = stringResource(R.string.todos_repeat_pass_text),
                )
            }
        }
        if (onSkip != null) {
            PaiButton(
                stringResource(R.string.todos_one_skip),
                { sheet.close(onSkip) },
                Modifier.padding(start = 16.dp, top = 16.dp),
                style = PaiButtonStyle.Soft,
                icon = PaiIcons.skipNext,
            )
        }
    }
}

private const val MOST = 99
private val UNITS =
    listOf(
        "day" to R.plurals.todos_repeat_days,
        "week" to R.plurals.todos_repeat_weeks,
        "month" to R.plurals.todos_repeat_months,
        "year" to R.plurals.todos_repeat_years,
    )

/** Whether both say the same for a todo of [day]: a weekly rule that names no weekday means the one it stands on. */
private fun TodoRepeat.sameAs(
    other: TodoRepeat,
    day: LocalDate,
): Boolean =
    every == other.every &&
        unit == other.unit &&
        mode == other.mode &&
        skipMissed == other.skipMissed &&
        until == other.until &&
        weekdaysOn(day) == other.weekdaysOn(day) &&
        TodoRepeats.monthDay(this) == TodoRepeats.monthDay(other)

private fun TodoRepeat.weekdaysOn(day: LocalDate): List<DayOfWeek> =
    TodoRepeats.weekdays(this).ifEmpty { if (unit == "week") listOf(day.dayOfWeek) else emptyList() }
