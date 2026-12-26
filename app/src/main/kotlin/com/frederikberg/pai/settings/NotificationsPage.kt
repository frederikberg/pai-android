package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.kit.settings.NotificationRow
import com.frederikberg.pai.kit.settings.NotificationRows
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.RowOpens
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
 * What reaches the person. This phone first: its push state ([thisPhone]), pausing it and sleep mode
 * ([pauseAndSleep]). Then, drawn from the server's list of kinds and nothing else: one switch per kind that turns it
 * off everywhere, a tick per kind for this phone, the other devices, and a mail switch for the kinds that mail.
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
    pauseAndSleep: @Composable () -> Unit = {},
) {
    PageIntro(stringResource(R.string.settings_notifications_intro))
    thisPhone()
    pauseAndSleep()
    if (rows.isNotEmpty()) {
        PageSection(
            stringResource(R.string.settings_notifications_reach),
            stringResource(R.string.settings_notifications_reach_intro),
        ) {
            rows.forEach { row ->
                PaiSwitchRow(
                    row.kind.label.ifBlank { row.kind.id },
                    row.everywhere,
                    { onEverywhere(row, it) },
                    Modifier.testTag(NotificationTags.everywhere(row.kind.id)),
                    second = row.kind.help.ifBlank { null },
                )
            }
        }
        if (NotificationRows.reachesNothing(rows)) {
            NoticeCard(
                stringResource(R.string.settings_notifications_nothing),
                Modifier.padding(top = 8.dp).testTag(NotificationTags.NOTHING),
            )
        }
    }
    val ticks = rows.filter { it.phoneTick != null }
    if (phoneKnown && ticks.isNotEmpty()) {
        PageSection(
            stringResource(R.string.settings_notifications_this_phone_ticks),
            stringResource(R.string.settings_notifications_ticks_intro),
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
    } else if (!phoneKnown && rows.isNotEmpty()) {
        PageIntro(
            stringResource(R.string.settings_notifications_ticks_unavailable),
            Modifier.padding(top = 12.dp).testTag(NotificationTags.TICKS_UNAVAILABLE),
        )
    }
    val mailRows = rows.filter { it.mail != null }
    if (mailRows.isNotEmpty()) {
        PageSection(
            stringResource(R.string.settings_notifications_mail),
            stringResource(R.string.settings_notifications_mail_intro),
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
    if (otherDevices.isNotEmpty()) {
        PageSection(
            stringResource(R.string.settings_other_devices),
            stringResource(R.string.settings_other_devices_intro),
        ) {
            otherDevices.forEach { device ->
                val until = pausedUntil(device)
                PaiRow(
                    title = device.name.ifBlank { stringResource(device.kind.label) },
                    modifier = Modifier.testTag(NotificationTags.device(device.id)),
                    second =
                        if (until == null) {
                            stringResource(device.kind.label)
                        } else {
                            stringResource(
                                R.string.settings_device_paused_until,
                                PaiTime.inSentence(LocalContext.current, until),
                            )
                        },
                    opens = RowOpens.Place,
                    onClick = { onOpenDevice(device) },
                )
            }
        }
    }
}

/** One kind on one target; while the kind is off everywhere the row says so (it still can be switched). */
@Composable
internal fun TickRow(
    label: String,
    checked: Boolean,
    dimmed: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
) {
    PaiSwitchRow(
        label,
        checked,
        onChange,
        Modifier.testTag(tag),
        second = if (dimmed) stringResource(R.string.settings_notifications_off_everywhere) else null,
    )
}
