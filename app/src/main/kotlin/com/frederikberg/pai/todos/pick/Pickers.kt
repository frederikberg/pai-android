package com.frederikberg.pai.todos.pick

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.kit.todos.TagColors
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.todos.todoIcon
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.theme.PaiColors
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

// The sheets that choose one thing for a todo, for several at once, or for one that is not added yet. Each gives back
// what was chosen; what becomes of it is the caller's.

/** What the When sheet gives back. */
sealed interface DayChoice {
    data class On(
        val day: TodoWhen,
    ) : DayChoice

    data object Someday : DayChoice

    data object None : DayChoice
}

/** A day with an optional time and length. The quick days choose and close at once; a day in the calendar waits for Done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhenSheet(
    value: TodoWhen?,
    today: LocalDate,
    onDone: (DayChoice) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var time by rememberSaveable { mutableStateOf(value?.time) }
    var minutes by rememberSaveable { mutableStateOf(value?.minutes) }
    var clock by rememberSaveable { mutableStateOf(false) }
    val start = value?.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val calendar = rememberDatePickerState(initialSelectedDateMillis = (start ?: today).millis())

    PaiSheet(
        onClose,
        title = stringResource(R.string.todos_when),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.todos_pick_done),
                {
                    val day = calendar.selectedDateMillis?.day() ?: today
                    sheet.close {
                        onDone(
                            DayChoice.On(TodoWhen(day.toString(), time, minutes.takeIf { time != null })),
                        )
                    }
                },
                Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
            )
        },
    ) { sheet ->
        fun on(day: LocalDate) =
            sheet.close { onDone(DayChoice.On(TodoWhen(day.toString(), time, minutes.takeIf { time != null }))) }
        ChipRow(Modifier.padding(bottom = 4.dp)) {
            PaiChip(stringResource(R.string.kit_today), selected = start == today) { on(today) }
            PaiChip(
                stringResource(R.string.kit_tomorrow),
                selected = start == today.plusDays(1),
            ) { on(today.plusDays(1)) }
            PaiChip(stringResource(R.string.todos_this_weekend)) {
                on(today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)))
            }
            PaiChip(
                stringResource(R.string.todos_next_week),
            ) { on(today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))) }
            PaiChip(stringResource(R.string.todos_someday)) { sheet.close { onDone(DayChoice.Someday) } }
            PaiChip(stringResource(R.string.todos_no_date)) { sheet.close { onDone(DayChoice.None) } }
        }
        DatePicker(
            calendar,
            title = null,
            headline = null,
            showModeToggle = false,
            colors = DatePickerDefaults.colors(containerColor = PaiColors.current.card),
        )
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            PaiRow(
                stringResource(R.string.todos_time),
                leading = { PaiIcon(PaiIcons.schedule, null) },
                value = time?.let { TodoWords.time(context, it) } ?: stringResource(R.string.todos_none),
                opens = RowOpens.Here(clock),
                onClick = {
                    clock = !clock
                    if (clock && time == null) time = "12:00"
                },
            )
            if (clock) {
                TimeFields(time ?: "12:00", { time = it }) {
                    time = null
                    clock = false
                }
            }
        }
        if (time != null) {
            ChipRow(Modifier.padding(top = 12.dp)) {
                LENGTHS.forEach { length ->
                    PaiChip(lengthWords(length), selected = minutes == length) {
                        minutes = length.takeIf { it != minutes }
                    }
                }
            }
        }
    }
}

private val LENGTHS = listOf(15, 30, 60, 120)

@Composable
private fun lengthWords(minutes: Int): String =
    if (minutes < 60) {
        stringResource(R.string.todos_minutes, minutes)
    } else {
        stringResource(R.string.todos_hours, minutes / 60)
    }

/** Two number fields first, the clock face behind a chip. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeFields(
    time: String,
    onTime: (String) -> Unit,
    onNone: () -> Unit,
) {
    val state =
        rememberTimePickerState(
            time.substringBefore(':').toIntOrNull() ?: 12,
            time.substringAfter(':').take(2).toIntOrNull() ?: 0,
        )
    var face by rememberSaveable { mutableStateOf(false) }
    val now = "%02d:%02d".format(state.hour, state.minute)
    androidx.compose.runtime.LaunchedEffect(now) { onTime(now) }
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (face) TimePicker(state) else TimeInput(state)
        ChipRow {
            PaiChip(stringResource(if (face) R.string.todos_time_type else R.string.todos_time_face), selected = true) {
                face = !face
            }
            PaiChip(stringResource(R.string.todos_no_time), selected = true, onClick = onNone)
        }
    }
}

private fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.day(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * The tags of [all] with the ones in [chosen] ticked, and a new one from what was typed. [mixed] are on some of several
 * todos only. [onDone] gets what was added and what was taken away.
 */
@Composable
fun TagSheet(
    all: List<String>,
    chosen: Set<String>,
    colors: TagColors,
    onDone: (add: Set<String>, remove: Set<String>) -> Unit,
    onClose: () -> Unit,
    mixed: Set<String> = emptySet(),
) {
    val field = rememberTextFieldState()
    val now = remember { mutableStateListOf<String>().apply { addAll(chosen) } }
    val made = remember { mutableStateListOf<String>() }
    val typed =
        field.text
            .toString()
            .trim()
            .trimStart('#', '@')
            .replace(' ', '-')

    fun toggle(tag: String) {
        if (tag in now) now.remove(tag) else now.add(tag)
    }

    fun create() {
        if (typed.isEmpty()) return
        val known = (made + all).firstOrNull { it.equals(typed, ignoreCase = true) }
        if (known == null) made.add(0, typed)
        if ((known ?: typed) !in now) now.add(known ?: typed)
        field.clearText()
    }
    PaiSheet(
        onClose,
        title = stringResource(R.string.todos_tags),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.todos_pick_done),
                { sheet.close { onDone(now.toSet() - chosen, chosen - now.toSet()) } },
                Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
            )
        },
    ) {
        PaiField(
            field,
            stringResource(R.string.todos_tag_hint),
            Modifier.padding(horizontal = 16.dp).testTag(TodosTags.TAG_FIELD),
            leadingIcon = PaiIcons.search,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { create() },
        )
        val found = (made + all).distinctBy { it.lowercase() }.filter { it.contains(typed, ignoreCase = true) }
        PaiGroup(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            if (typed.isNotEmpty() && found.none { it.equals(typed, ignoreCase = true) }) {
                PaiRow(
                    stringResource(R.string.todos_tag_create, typed),
                    leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
                    onClick = ::create,
                )
            }
            found.forEach { tag ->
                PaiRow(
                    tag,
                    leading = { PaiIcon(PaiIcons.sell, null, tint = colors.of(tag).onPage) },
                    second = if (tag in mixed && tag !in now) stringResource(R.string.todos_tag_on_some) else null,
                    trailing = {
                        if (tag in now) {
                            PaiIcon(
                                PaiIcons.check,
                                stringResource(R.string.todos_chosen),
                                tint = PaiColors.current.accentText,
                            )
                        }
                    },
                    onClick = { toggle(tag) },
                )
            }
        }
    }
}

/** One of the person's lists. */
@Composable
fun ListSheet(
    lists: List<TodoList>,
    chosen: String?,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    title: String = stringResource(R.string.todos_list),
) {
    PaiSheet(onClose, title = title) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            lists.forEach { list ->
                val look = TodoLook.of(list)
                PaiRow(
                    list.name,
                    leading = { PaiIcon(todoIcon(look.icon), null, tint = look.color.onPage) },
                    trailing = { PaiRadio(list.id == chosen) },
                    onClick = { sheet.close { onPick(list.id) } },
                )
            }
        }
    }
}

/** What a reminder counts from. */
sealed interface ReminderChoice {
    /** At the time the todo is planned for. */
    data object AtItsTime : ReminderChoice

    data class At(
        val date: String,
        val time: String,
    ) : ReminderChoice
}

/** A reminder at the todo's own time (when it has one, [ownTime]) or at a moment of its own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderSheet(
    ownTime: Boolean,
    today: LocalDate,
    onDone: (ReminderChoice) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var day by rememberSaveable { mutableStateOf(today.toString()) }
    var time by rememberSaveable { mutableStateOf("09:00") }
    var calendarOpen by rememberSaveable { mutableStateOf(false) }
    var clock by rememberSaveable { mutableStateOf(true) }
    val calendar = rememberDatePickerState(initialSelectedDateMillis = today.millis())
    calendar.selectedDateMillis?.let { millis ->
        androidx.compose.runtime.LaunchedEffect(millis) { day = millis.day().toString() }
    }
    PaiSheet(
        onClose,
        title = stringResource(R.string.todos_reminder),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.todos_pick_done),
                { sheet.close { onDone(ReminderChoice.At(day, time)) } },
                Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
            )
        },
    ) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            if (ownTime) {
                PaiRow(
                    stringResource(R.string.todos_reminder_at_time),
                    leading = { PaiIcon(PaiIcons.notifications, null) },
                    onClick = { sheet.close { onDone(ReminderChoice.AtItsTime) } },
                )
            }
            PaiRow(
                stringResource(R.string.todos_day),
                leading = { PaiIcon(PaiIcons.calendarMonth, null) },
                value = TodoWords.day(context, LocalDate.parse(day), today),
                opens = RowOpens.Here(calendarOpen),
                onClick = { calendarOpen = !calendarOpen },
            )
            if (calendarOpen) {
                DatePicker(
                    calendar,
                    title = null,
                    headline = null,
                    showModeToggle = false,
                    colors = DatePickerDefaults.colors(containerColor = PaiColors.current.field),
                )
            }
            PaiRow(
                stringResource(R.string.todos_time),
                leading = { PaiIcon(PaiIcons.schedule, null) },
                value = TodoWords.time(context, time),
                opens = RowOpens.Here(clock),
                onClick = { clock = !clock },
            )
            if (clock) TimeFields(time, { time = it }) { clock = false }
        }
    }
}
