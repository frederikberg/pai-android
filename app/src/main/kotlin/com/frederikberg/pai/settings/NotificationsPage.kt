package com.frederikberg.pai.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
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
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.kit.settings.NotificationRow
import com.frederikberg.pai.kit.settings.NotificationRows
import java.time.Instant

object NotificationTags {
    fun everywhere(kindId: String) = "notifications-everywhere-$kindId"

    fun phone(kindId: String) = "notifications-phone-$kindId"

    fun mail(kindId: String) = "notifications-mail-$kindId"

    fun device(deviceId: String) = "notifications-device-$deviceId"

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
    otherDevices: List<PushDevice>,
    pausedUntil: (PushDevice) -> Instant?,
    onOpenDevice: (PushDevice) -> Unit,
    thisPhone: @Composable () -> Unit,
) {
    Text(
        stringResource(R.string.settings_notifications_synced_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
    if (otherDevices.isNotEmpty()) {
        PageSection(
            title = stringResource(R.string.settings_other_devices),
            scope = null,
            footer = stringResource(R.string.settings_other_devices_footer),
        ) {
            otherDevices.forEach { device ->
                OtherDeviceRow(device, pausedUntil(device)) { onOpenDevice(device) }
            }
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

/** One of the person's other devices: what it is and whether it is paused; a press opens its pause and ticks. */
@Composable
private fun OtherDeviceRow(
    device: PushDevice,
    pausedUntil: Instant?,
    onOpen: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(device.name.ifBlank { stringResource(device.kind.label) }) },
        supportingContent = {
            Text(
                if (pausedUntil == null) {
                    stringResource(device.kind.label)
                } else {
                    stringResource(R.string.settings_device_paused_until, pausedUntil.shortText())
                },
            )
        },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onOpen).testTag(NotificationTags.device(device.id)),
    )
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

/** One kind on one target, a switch like the kind's own; dimmed, with the reason, while the kind is off everywhere (it still can be switched). */
@Composable
internal fun TickRow(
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
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (dimmed) {
                Text(
                    stringResource(R.string.settings_notifications_off_everywhere),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

private const val DIMMED = 0.6f
