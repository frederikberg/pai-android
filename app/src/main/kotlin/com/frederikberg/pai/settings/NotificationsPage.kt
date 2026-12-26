package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.kit.settings.NotificationRow
import com.frederikberg.pai.kit.settings.NotificationRows
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSwitch
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.RowOpens
import java.time.Instant

object NotificationTags {
    fun everywhere(kindId: String) = "notifications-everywhere-$kindId"

    fun kind(kindId: String) = "notifications-kind-$kindId"

    fun phone(kindId: String) = "notifications-phone-$kindId"

    fun mail(kindId: String) = "notifications-mail-$kindId"

    fun device(deviceId: String) = "notifications-device-$deviceId"

    const val SLEEP = "notifications-sleep"
    const val TICKS_UNAVAILABLE = "notifications-ticks-unavailable"
    const val NOTHING = "notifications-nothing"
}

/**
 * What may notify the person. This phone first: its push state ([thisPhone]) and pausing it ([pause]). Then one list
 * of the server's kinds, each with one switch for whether it may notify at all; a row opens to where (this phone,
 * mail). Sleep mode ([sleepValue] is what it is set to) and the other devices have their own pages.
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
    sleepValue: String,
    onOpenSleep: () -> Unit,
    thisPhone: @Composable () -> Unit,
    pause: @Composable () -> Unit = {},
) {
    PageIntro(stringResource(R.string.settings_notifications_intro))
    thisPhone()
    pause()
    if (rows.isNotEmpty()) {
        PageSection(stringResource(R.string.settings_notifications_reach)) {
            rows.forEach { row -> KindRows(row, onEverywhere, onPhoneTick, onMail) }
        }
        if (NotificationRows.reachesNothing(rows)) {
            NoticeCard(
                stringResource(R.string.settings_notifications_nothing),
                Modifier.padding(top = 8.dp).testTag(NotificationTags.NOTHING),
            )
        }
        if (!phoneKnown) {
            PageIntro(
                stringResource(R.string.settings_notifications_ticks_unavailable),
                Modifier.padding(top = 8.dp).testTag(NotificationTags.TICKS_UNAVAILABLE),
            )
        }
    }
    PageSection(null, modifier = Modifier.padding(top = 20.dp)) {
        PaiRow(
            title = stringResource(R.string.settings_sleep_switch),
            modifier = Modifier.testTag(NotificationTags.SLEEP),
            value = sleepValue,
            opens = RowOpens.Place,
            onClick = onOpenSleep,
        )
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

/**
 * One kind: its switch turns it off everywhere. While it is on and there is a choice of where, the rest of the row
 * opens that choice under it, and the second line says so when this phone is left out.
 */
@Composable
private fun KindRows(
    row: NotificationRow,
    onEverywhere: (NotificationRow, Boolean) -> Unit,
    onPhoneTick: (NotificationRow, Boolean) -> Unit,
    onMail: (NotificationRow, Boolean) -> Unit,
) {
    val id = row.kind.id
    val label = row.kind.label.ifBlank { id }
    val choices = row.everywhere && (row.phoneTick != null || row.mail != null)
    val second =
        when {
            !row.everywhere -> stringResource(R.string.settings_notifications_off_everywhere)
            row.phoneTick == false -> stringResource(R.string.settings_notifications_not_here)
            else -> row.kind.help.ifBlank { null }
        }
    if (!choices) {
        PaiSwitchRow(
            label,
            row.everywhere,
            { onEverywhere(row, it) },
            Modifier.testTag(NotificationTags.everywhere(id)),
            second = second,
        )
        return
    }
    var open by rememberSaveable(id) { mutableStateOf(false) }
    Column {
        PaiRow(
            title = label,
            modifier = Modifier.testTag(NotificationTags.kind(id)),
            second = second,
            secondLines = 4,
            trailing = {
                PaiSwitch(
                    row.everywhere,
                    { onEverywhere(row, it) },
                    Modifier.testTag(NotificationTags.everywhere(id)).semantics { contentDescription = label },
                )
            },
            opens = RowOpens.Here(open),
            onClick = { open = !open },
        )
        if (!open) return@Column
        val inset = Modifier.padding(start = 20.dp)
        row.phoneTick?.let { ticked ->
            PaiSwitchRow(
                stringResource(R.string.settings_notifications_on_phone),
                ticked,
                { onPhoneTick(row, it) },
                inset.testTag(NotificationTags.phone(id)),
            )
        }
        row.mail?.let { mails ->
            PaiSwitchRow(
                stringResource(R.string.settings_notifications_by_mail),
                mails,
                { onMail(row, it) },
                inset.testTag(NotificationTags.mail(id)),
            )
        }
    }
}

/** One kind on one device; while the kind is off on all devices its switch is off and says why. */
@Composable
internal fun TickRow(
    label: String,
    checked: Boolean,
    offEverywhere: Boolean,
    onChange: (Boolean) -> Unit,
    tag: String,
) {
    PaiSwitchRow(
        label,
        checked && !offEverywhere,
        onChange,
        Modifier.testTag(tag),
        second = if (offEverywhere) stringResource(R.string.settings_notifications_off_change) else null,
        enabled = !offEverywhere,
    )
}
