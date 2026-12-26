package com.frederikberg.pai.todos.settings

import android.content.Context
import android.content.res.Resources
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoDefaultNudge
import com.frederikberg.pai.kit.todos.NudgeKind
import com.frederikberg.pai.kit.todos.setDefaultNudges
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.notifications.NOTIFICATION_SETTINGS_CATEGORY
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

/** The reminders todos get by themselves when they are given a day, a time or a deadline. */
@Composable
internal fun RemindersPage(
    at: Arranging,
    nav: AppNavigator,
) {
    val nudges = at.me?.prefs?.defaultNudges
    var asking by rememberSaveable { mutableStateOf<Pair<NudgeKind, Int>?>(null) }
    val context = LocalContext.current
    ArrangePage(stringResource(R.string.todos_reminders), nav::back, ready = nudges != null, retry = at.retry) {
        nudges ?: return@ArrangePage
        Explained(stringResource(R.string.todos_reminders_text))
        NudgeKind.entries.forEach { kind ->
            val entries = kind.of(nudges)
            SectionLabel(
                stringResource(
                    when (kind) {
                        NudgeKind.Timed -> R.string.todos_remind_timed
                        NudgeKind.Day -> R.string.todos_remind_day
                        NudgeKind.Deadline -> R.string.todos_remind_deadline
                    },
                ),
                inset = 4.dp,
            )
            PaiGroup {
                entries.forEachIndexed { index, entry ->
                    PaiRow(
                        entry.words(context),
                        leading = { PaiIcon(Sign.Reminder.icon, null, tint = PaiColors.current.on2) },
                        opens = RowOpens.Place,
                        onClick = { asking = kind to index },
                    )
                }
                if (entries.size < NudgeKind.MOST) {
                    PaiRow(
                        stringResource(R.string.todos_remind_add),
                        Modifier.testTag(TodosTags.settings("remind-${kind.name}")),
                        leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
                        titleStyle = PaiType.row.copy(color = PaiColors.current.accentText),
                        onClick = { asking = kind to entries.size },
                    )
                }
            }
        }
        SectionLabel(stringResource(R.string.todos_remind_where), inset = 4.dp)
        PaiGroup {
            PaiRow(
                stringResource(R.string.todos_remind_where_row),
                leading = { PaiIcon(Sign.Settings.icon, null, tint = PaiColors.current.on2) },
                opens = RowOpens.Place,
                onClick = { nav.open(Route.SettingsPage(NOTIFICATION_SETTINGS_CATEGORY)) },
            )
        }
    }
    val (kind, index) = asking ?: return
    nudges ?: return
    ReminderEntrySheet(
        kind,
        kind.of(nudges).getOrNull(index),
        { at.store.setDefaultNudges(kind.with(nudges, index, it)) },
    ) { asking = null }
}

/** "15 minutes before", "2 days before at 17:00", "On the day at 09:00". */
internal fun TodoDefaultNudge.words(context: Context): String {
    val res: Resources = context.resources
    val before = minutes
    if (before != null) {
        return when {
            before == 0 -> res.getString(R.string.todos_remind_at_time)
            before % HOUR == 0 ->
                res.getQuantityString(R.plurals.todos_hours_before, before / HOUR, before / HOUR)
            else -> res.getQuantityString(R.plurals.todos_minutes_before, before, before)
        }
    }
    val days = days ?: 0
    val clock = TodoWords.time(context, (time ?: EVENING).take(CLOCK))
    return if (days == 0) {
        res.getString(R.string.todos_remind_on_day, clock)
    } else {
        res.getQuantityString(R.plurals.todos_days_before_at, days, days, clock)
    }
}

/** One default reminder: how long before, and for days at what time. [entry] is null for a new one. */
@Composable
internal fun ReminderEntrySheet(
    kind: NudgeKind,
    entry: TodoDefaultNudge?,
    onDone: (TodoDefaultNudge?) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val start =
        entry ?: when (kind) {
            NudgeKind.Timed -> TodoDefaultNudge(minutes = 15)
            NudgeKind.Day -> TodoDefaultNudge(days = 0, time = MORNING)
            NudgeKind.Deadline -> TodoDefaultNudge(days = 1, time = EVENING)
        }
    var minutes by rememberSaveable { mutableStateOf(start.minutes) }
    var days by rememberSaveable { mutableStateOf(start.days) }
    var time by rememberSaveable { mutableStateOf((start.time ?: EVENING).take(CLOCK)) }
    var clock by rememberSaveable { mutableStateOf(false) }
    var other by rememberSaveable { mutableStateOf(false) }
    if (clock) {
        TimeSheet(stringResource(R.string.todos_remind_at), time, { time = it }) { clock = false }
        return
    }
    val now = minutes?.let { TodoDefaultNudge(minutes = it) } ?: TodoDefaultNudge(days = days ?: 0, time = time)
    PaiSheet(
        onClose,
        title = stringResource(if (entry == null) R.string.todos_remind_add else R.string.todos_reminder),
        footer = { sheet ->
            Column {
                PaiButton(
                    stringResource(R.string.todos_pick_done),
                    { sheet.close { onDone(now) } },
                    Modifier.fillMaxWidth().testTag(TodosTags.PICK_DONE),
                )
                if (entry != null) {
                    PaiButton(
                        stringResource(R.string.todos_remind_remove),
                        { sheet.close { onDone(null) } },
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        style = PaiButtonStyle.Danger,
                    )
                }
            }
        },
    ) {
        Text(
            now.words(context),
            style = PaiType.title,
            color = PaiColors.current.on,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        ChipRow {
            if (kind == NudgeKind.Timed) {
                MINUTES.forEach { value ->
                    PaiChip(TodoDefaultNudge(minutes = value).words(context), selected = minutes == value) {
                        minutes = value
                        days = null
                        other = false
                    }
                }
            }
            DAYS.forEach { value ->
                PaiChip(daysChip(value), selected = minutes == null && days == value) {
                    minutes = null
                    days = value
                    other = false
                }
            }
            PaiChip(stringResource(R.string.todos_remind_other), selected = other) { other = !other }
        }
        if (other) {
            val value = minutes ?: days ?: 0
            val count = if (minutes != null) R.string.todos_remind_minutes else R.string.todos_remind_days
            Column(Modifier.sheetMargin().belowField()) {
                PaiField(
                    if (value == 0) "" else "$value",
                    { typed ->
                        val number = typed.filter(Char::isDigit).take(DIGITS).toIntOrNull() ?: 0
                        if (minutes != null) {
                            minutes = number.coerceAtMost(MOST_MINUTES)
                        } else {
                            days = number.coerceAtMost(MOST_DAYS)
                        }
                    },
                    stringResource(R.string.todos_remind_number),
                    Modifier.focusWhenShown(),
                    revision = minutes == null,
                    label = stringResource(count),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        }
        if (minutes == null) {
            PaiGroup(Modifier.sheetMargin().belowField()) {
                PaiRow(
                    stringResource(R.string.todos_remind_at),
                    leading = { PaiIcon(PaiIcons.schedule, null) },
                    value = TodoWords.time(context, time),
                    opens = RowOpens.Place,
                    onClick = { clock = true },
                )
            }
        }
    }
}

@Composable
private fun daysChip(days: Int) =
    if (days == 0) {
        stringResource(R.string.todos_remind_same_day)
    } else {
        androidx.compose.ui.res
            .pluralStringResource(R.plurals.todos_days_before, days, days)
    }

private const val HOUR = 60
private const val CLOCK = 5
private const val DIGITS = 5

/** The most the server takes. */
private const val MOST_MINUTES = 20_160
private const val MOST_DAYS = 60
private const val MORNING = "09:00"
private const val EVENING = "17:00"
private val MINUTES = listOf(0, 5, 15, 30, 60, 120)
private val DAYS = listOf(0, 1, 2, 7)
