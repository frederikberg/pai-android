package com.frederikberg.pai.todos.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.kit.todos.CalendarDialog
import com.frederikberg.pai.kit.todos.CalendarFailure
import com.frederikberg.pai.kit.todos.CalendarRows
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import java.time.LocalDate
import java.time.ZoneId

/** Disconnecting: the server's count of the events a removal deletes comes first. */
@Composable
fun DisconnectDialog(
    dialog: CalendarDialog.Disconnect,
    onConfirm: (removeEvents: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var remove by remember { mutableStateOf(false) }
    val events = dialog.events
    PaiSheet(
        onDismiss,
        title = stringResource(R.string.todos_cal_disconnect_title, dialog.link.calendarName),
        footer = {
            PaiButton(
                stringResource(R.string.todos_cal_disconnect),
                style = PaiButtonStyle.Danger,
                onClick =
                    { onConfirm(remove) },
                enabled = events != null && !dialog.busy,
                modifier = Modifier.fillMaxWidth(),
            )
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.todos_cal_disconnect_todos))
            Option(
                !remove,
                { remove = false },
                enabled = true,
            ) { Text(stringResource(R.string.todos_cal_disconnect_leave)) }
            Option(remove, { remove = true }, enabled = events != null && events > 0) {
                Column {
                    Text(
                        if (events == null) {
                            stringResource(R.string.todos_cal_counting)
                        } else {
                            pluralStringResource(R.plurals.todos_cal_disconnect_remove, events, events)
                        },
                    )
                    if (remove) {
                        Text(
                            stringResource(R.string.todos_cal_disconnect_background),
                            style = PaiType.body2,
                        )
                    }
                }
            }
            dialog.failure?.let { Problem(it) }
        }
    }
}

/**
 * Undo since: pick the oldest change to take back, read what that takes back, then confirm. The list scrolls on its
 * own and the count sentence and the buttons stay in view, however many changes there are.
 */
@Composable
fun UndoSinceDialog(
    dialog: CalendarDialog.UndoSince,
    zone: ZoneId,
    onPick: (CalendarActivityLine) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val counts = dialog.counts
    val today = remember(zone) { LocalDate.now(zone) }
    PaiSheet(
        onDismiss,
        title = stringResource(R.string.todos_cal_undo_since),
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (counts != null) {
                    Text(
                        pluralStringResource(
                            R.plurals.todos_cal_undo_counts,
                            counts.changes,
                            counts.changes,
                            counts.todos,
                        ) +
                            if (counts.removesTodos > 0) {
                                " " +
                                    pluralStringResource(
                                        R.plurals.todos_cal_undo_removes,
                                        counts.removesTodos,
                                        counts.removesTodos,
                                    )
                            } else {
                                ""
                            },
                        modifier = Modifier.padding(top = 8.dp).testTag(CalendarTags.UNDO_SINCE_COUNTS),
                    )
                } else if (dialog.from != null && dialog.busy) {
                    Text(stringResource(R.string.todos_cal_counting), modifier = Modifier.padding(top = 8.dp))
                }
                dialog.failure?.let { Problem(it) }
                PaiButton(
                    if (counts != null) {
                        pluralStringResource(R.plurals.todos_cal_undo_confirm, counts.changes, counts.changes)
                    } else {
                        stringResource(R.string.todos_undo)
                    },
                    onConfirm,
                    enabled = counts != null && counts.changes > 0 && !dialog.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            when {
                dialog.busy && dialog.lines.isEmpty() -> Text(stringResource(R.string.todos_cal_counting))
                dialog.lines.isEmpty() -> Text(stringResource(R.string.todos_cal_activity_none))
                else -> {
                    Text(stringResource(R.string.todos_cal_undo_since_pick, dialog.link.calendarName))
                    Column(
                        Modifier
                            .testTag(CalendarTags.UNDO_SINCE_LIST),
                    ) {
                        dialog.lines.forEach { line ->
                            Option(dialog.from?.id == line.id, { onPick(line) }, enabled = !dialog.busy) {
                                Text(line.text, style = PaiType.body)
                                val meta =
                                    listOfNotNull(
                                        CalendarRows.timeWords(line.at, zone, today),
                                        stringResource(R.string.todos_cal_undone).takeIf { line.undone },
                                    ).joinToString(" · ")
                                if (meta.isNotEmpty()) {
                                    Text(
                                        meta,
                                        style = PaiType.body2,
                                        color = PaiColors.current.on2,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Removing an account forgets its password for good, so it asks first. */
@Composable
fun RemoveAccountDialog(
    account: CalendarAccount,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    PaiDialog(
        stringResource(R.string.todos_cal_remove_title, CalendarRows.accountName(account)),
        stringResource(R.string.todos_cal_remove_body),
        stringResource(R.string.todos_cal_remove_confirm),
        stringResource(R.string.todos_cal_cancel),
        onConfirm,
        onDismiss,
        confirmModifier = Modifier.testTag(CalendarTags.REMOVE_CONFIRM),
    )
}

/** A new password for an account whose sign-in the server refused; kept in this dialog's memory until sent. */
@Composable
fun PasswordDialog(
    account: CalendarAccount,
    failure: CalendarFailure?,
    busy: Boolean,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    // A refused password is the one case where what was typed was wrong: the field starts empty again.
    LaunchedEffect(failure) { if (failure?.code == "calendar_sign_in") password = "" }
    PaiSheet(
        onDismiss,
        title = stringResource(R.string.todos_cal_new_password_title, account.username),
        footer = {
            PaiButton(
                stringResource(R.string.todos_cal_update_password),
                { onSend(password) },
                enabled = password.isNotEmpty() && !busy,
                modifier = Modifier.fillMaxWidth().testTag(CalendarTags.PASSWORD_SAVE),
            )
        },
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            PasswordField(
                password,
                { password = it },
                canSubmit = password.isNotEmpty() && !busy,
                CalendarTags.NEW_PASSWORD,
            ) {
                onSend(password)
            }
            Text(
                stringResource(R.string.todos_cal_password_help),
                style = PaiType.body2,
                modifier = Modifier.padding(top = 8.dp),
            )
            failure?.let { Problem(it, passwordOnly = true) }
        }
    }
}

@Composable
private fun Problem(
    failure: CalendarFailure,
    passwordOnly: Boolean = false,
) {
    Text(
        failureWords(failure, passwordOnly),
        color = PaiColors.current.red.text,
        modifier = Modifier.padding(top = 8.dp).testTag(CalendarTags.ERROR),
    )
}

@Composable
private fun Option(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean,
    content: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PaiRadio(selected)
        Column(Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp)) { content() }
    }
}
