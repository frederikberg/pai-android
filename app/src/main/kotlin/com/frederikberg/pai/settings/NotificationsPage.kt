package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.settings.NotificationRow
import com.frederikberg.pai.kit.settings.NotificationRows

object NotificationTags {
    fun everywhere(kindId: String) = "notifications-everywhere-$kindId"

    fun phone(kindId: String) = "notifications-phone-$kindId"

    fun mail(kindId: String) = "notifications-mail-$kindId"

    const val TICKS_UNAVAILABLE = "notifications-ticks-unavailable"
    const val NOTHING = "notifications-nothing"
}

/**
 * What reaches the person, drawn from the server's list of kinds and nothing else: one switch per kind
 * that turns it off everywhere, this phone's push section with a tick per kind for this phone, and a
 * mail switch for the kinds that mail. A kind the server adds later gets its rows with no change here.
 */
@Composable
fun NotificationsPage(
    rows: List<NotificationRow>,
    phoneKnown: Boolean,
    onEverywhere: (NotificationRow, Boolean) -> Unit,
    onPhoneTick: (NotificationRow, Boolean) -> Unit,
    onMail: (NotificationRow, Boolean) -> Unit,
    thisPhone: @Composable () -> Unit,
) {
    if (rows.isNotEmpty()) {
        PageSection(
            title = stringResource(R.string.settings_notifications_reach),
            scope = stringResource(R.string.settings_scope_synced),
        ) {
            rows.forEach { row ->
                ToggleRow(
                    label = row.kind.label.ifBlank { row.kind.id },
                    help = row.kind.help,
                    checked = row.everywhere,
                    onChange = { onEverywhere(row, it) },
                    tag = NotificationTags.everywhere(row.kind.id),
                )
            }
            if (NotificationRows.reachesNothing(rows)) {
                Text(
                    stringResource(R.string.settings_notifications_nothing),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(NotificationTags.NOTHING),
                )
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        thisPhone()
        val ticks = rows.filter { it.phoneTick != null }
        if (phoneKnown && ticks.isNotEmpty()) {
            PageSection(
                title = stringResource(R.string.settings_notifications_this_phone_ticks),
                scope = null,
                footer = stringResource(R.string.settings_notifications_ticks_footer),
            ) {
                ticks.forEach { row ->
                    TickRow(
                        label = row.kind.label.ifBlank { row.kind.id },
                        checked = row.phoneTick == true,
                        dimmed = !row.everywhere,
                        onChange = { onPhoneTick(row, it) },
                        tag = NotificationTags.phone(row.kind.id),
                    )
                }
            }
        } else if (!phoneKnown) {
            Text(
                stringResource(R.string.settings_notifications_ticks_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(NotificationTags.TICKS_UNAVAILABLE),
            )
        }
    }
    val mailRows = rows.filter { it.mail != null }
    if (mailRows.isNotEmpty()) {
        PageSection(
            title = stringResource(R.string.settings_notifications_mail),
            scope = stringResource(R.string.settings_scope_synced),
            footer = stringResource(R.string.settings_notifications_mail_footer),
        ) {
            mailRows.forEach { row ->
                TickRow(
                    label = row.kind.label.ifBlank { row.kind.id },
                    checked = row.mail == true,
                    dimmed = !row.everywhere,
                    onChange = { onMail(row, it) },
                    tag = NotificationTags.mail(row.kind.id),
                )
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    help: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (help.isNotBlank()) {
                Text(
                    help,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A tick for one kind on one target; dimmed, with the reason, while the kind is off everywhere (it still can be ticked). */
@Composable
private fun TickRow(
    label: String,
    checked: Boolean,
    dimmed: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (dimmed) DIMMED else 1f)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (dimmed) {
                Text(
                    stringResource(R.string.settings_notifications_off_everywhere),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private const val DIMMED = 0.6f
