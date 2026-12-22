package com.frederikberg.pai.todos.calendar

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.kit.todos.CalendarDialog
import com.frederikberg.pai.kit.todos.CalendarFailure
import com.frederikberg.pai.kit.todos.CalendarRows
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.todos_cal_disconnect_title, dialog.link.calendarName)) },
        text = {
            Column {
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
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                dialog.failure?.let { Problem(it) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(remove) }, enabled = events != null && !dialog.busy) {
                Text(stringResource(R.string.todos_cal_disconnect))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.todos_cal_cancel)) } },
    )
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.todos_cal_undo_since)) },
        text = {
            Column {
                when {
                    dialog.busy && dialog.lines.isEmpty() -> Text(stringResource(R.string.todos_cal_counting))
                    dialog.lines.isEmpty() -> Text(stringResource(R.string.todos_cal_activity_none))
                    else -> {
                        Text(stringResource(R.string.todos_cal_undo_since_pick, dialog.link.calendarName))
                        Column(
                            Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState())
                                .testTag(CalendarTags.UNDO_SINCE_LIST),
                        ) {
                            dialog.lines.forEach { line ->
                                Option(dialog.from?.id == line.id, { onPick(line) }, enabled = !dialog.busy) {
                                    Text(line.text, style = MaterialTheme.typography.bodyMedium)
                                    val meta =
                                        listOfNotNull(
                                            CalendarRows.timeWords(line.at, zone, today),
                                            stringResource(R.string.todos_cal_undone).takeIf { line.undone },
                                        ).joinToString(" · ")
                                    if (meta.isNotEmpty()) {
                                        Text(
                                            meta,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = counts != null && counts.changes > 0 && !dialog.busy) {
                Text(
                    if (counts != null) {
                        pluralStringResource(R.plurals.todos_cal_undo_confirm, counts.changes, counts.changes)
                    } else {
                        stringResource(R.string.todos_undo)
                    },
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.todos_cal_cancel)) } },
    )
}

/** Removing an account forgets its password for good, so it asks first. */
@Composable
fun RemoveAccountDialog(
    account: CalendarAccount,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.todos_cal_remove_title, CalendarRows.accountName(account))) },
        text = { Text(stringResource(R.string.todos_cal_remove_body)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag(CalendarTags.REMOVE_CONFIRM),
            ) { Text(stringResource(R.string.todos_cal_remove_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.todos_cal_cancel)) } },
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
    AlertDialog(
        onDismissRequest = onDismiss,
        // A tap beside the dialog does not throw away a typed password; Cancel and Back still close it.
        properties = DialogProperties(dismissOnClickOutside = password.isEmpty()),
        title = { Text(stringResource(R.string.todos_cal_new_password_title, account.username)) },
        text = {
            Column {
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
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
                failure?.let { Problem(it, passwordOnly = true) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSend(password) },
                enabled = password.isNotEmpty() && !busy,
                modifier = Modifier.testTag(CalendarTags.PASSWORD_SAVE),
            ) { Text(stringResource(R.string.todos_cal_update_password)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.todos_cal_cancel)) } },
    )
}

@Composable
private fun Problem(
    failure: CalendarFailure,
    passwordOnly: Boolean = false,
) {
    Text(
        failureWords(failure, passwordOnly),
        color = MaterialTheme.colorScheme.error,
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
        RadioButton(selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp)) { content() }
    }
}
