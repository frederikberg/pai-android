package com.frederikberg.pai.todos.sheet

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoNudge
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.kit.todos.Reminder
import com.frederikberg.pai.kit.todos.TodoReminders
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors

/**
 * What reminds the person of one todo: each reminder with the moment it rings and what became of it, and below them the
 * usual ones to add with one press. It stays open, so several are set in a row.
 */
@Composable
fun RemindersSheet(
    ui: TodoSheetUi,
    /** How many devices a reminder reaches; null when the server does not say. */
    devices: Int?,
    /** What the person's settings give this todo. */
    usual: List<Reminder>,
    onAdd: (Reminder) -> Unit,
    onUsual: () -> Unit,
    onOther: () -> Unit,
    onRemove: (TodoNudge) -> Unit,
    onAgain: (TodoNudge) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val todo = ui.todo
    PaiSheet(onClose, title = stringResource(R.string.todos_reminders)) { sheet ->
        if (devices == 0) {
            NoticeCard(
                stringResource(R.string.todos_reminders_nowhere),
                Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                icon = PaiIcons.notificationsOff,
            )
        }
        if (ui.nudges.isEmpty()) {
            androidx.compose.material3.Text(
                stringResource(R.string.todos_reminders_none),
                style = com.frederikberg.pai.ui.theme.PaiType.body2,
                color = PaiColors.current.on2,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        } else {
            PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                ui.nudges.forEach { nudge ->
                    val moment = momentOf(nudge, todo, ui.look.today)
                    PaiRow(
                        moment,
                        leading = { PaiIcon(Sign.Reminder.icon, null) },
                        second =
                            listOfNotNull(
                                TodoWords.reminder(context, TodoReminders.meaning(nudge)),
                                stringResource(R.string.todos_reminders_from_settings)
                                    .takeIf { nudge.origin == "default" },
                                becameOf(nudge)?.let { stringResource(it) },
                            ).joinToString(" · "),
                        trailing = {
                            PaiIconButton(
                                PaiIcons.close,
                                stringResource(R.string.todos_reminders_remove, moment),
                                { onRemove(nudge) },
                                tint = PaiColors.current.on2,
                            )
                        },
                    )
                    if (nudge.state in RANG && todo.status.isOpen) {
                        PaiButton(
                            stringResource(R.string.todos_reminders_again),
                            { onAgain(nudge) },
                            Modifier.padding(start = 16.dp),
                            style = PaiButtonStyle.Text,
                            icon = PaiIcons.snooze,
                        )
                    }
                }
            }
        }
        if (!todo.status.isOpen) return@PaiSheet
        SectionLabel(stringResource(R.string.todos_reminders_add))
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            val set = ui.nudges.map(TodoReminders::meaning)
            if (usual.any { it !in set }) {
                PaiRow(
                    stringResource(R.string.todos_reminders_defaults),
                    Modifier.testTag(TodosTags.field("reminder-defaults")),
                    leading = { PaiIcon(Sign.Settings.icon, null, tint = PaiColors.current.accentText) },
                    second = usual.joinToString(" · ") { TodoWords.reminder(context, it) },
                    secondLines = 3,
                    onClick = onUsual,
                )
            }
            TodoReminders.offered(todo, ui.look.today.atTime(ui.look.clock)).filter { it !in set }.forEach { offer ->
                val at = TodoReminders.moment(offer, todo)
                PaiRow(
                    TodoWords.reminder(context, offer),
                    leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
                    second =
                        at?.let {
                            val time = "%02d:%02d".format(it.hour, it.minute)
                            TodoWords.planned(context, TodoWhen("${it.toLocalDate()}", time), ui.look.today)
                        },
                    onClick = { onAdd(offer) },
                )
            }
            PaiRow(
                stringResource(R.string.todos_reminders_other),
                Modifier.testTag(TodosTags.field("reminder-other")),
                leading = { PaiIcon(PaiIcons.event, null, tint = PaiColors.current.accentText) },
                opens = RowOpens.Place,
                onClick = { sheet.close(onOther) },
            )
        }
    }
}

private val RANG = setOf("fired", "held", "missed")

/** What became of a reminder whose moment has come; null while it waits. */
private fun becameOf(nudge: TodoNudge): Int? =
    when (nudge.state) {
        "firing", "fired" ->
            if (nudge.delivered == 0) R.string.todos_reminder_sent_nowhere else R.string.todos_reminder_sent
        "held" -> R.string.todos_reminder_held
        "missed" -> R.string.todos_reminder_missed
        else -> null
    }
