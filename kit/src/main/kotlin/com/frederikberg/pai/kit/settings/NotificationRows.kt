package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.contract.PushDeviceKind

/**
 * One notification kind as the settings draw it: the server's entry with the person's answers to it.
 * Every page row comes from the served list, so a kind the server adds later has its rows with no
 * change here.
 */
data class NotificationRow(
    val kind: NotificationKindInfo,
    /** The everywhere switch ([NotificationKindInfo.everywhereKey]); off also stops the kind's mail. */
    val everywhere: Boolean,
    /** The mail switch; null for a kind that never mails. */
    val mail: Boolean?,
    /** This phone's tick; null while this phone is not registered or the kind cannot reach a phone of this kind. */
    val phoneTick: Boolean?,
)

object NotificationRows {
    /**
     * The rows of [state]'s kinds in the order served. [phone] is this phone's entry of the server's
     * device list: a kind is ticked unless its id is among the device's unticked ones.
     */
    fun of(
        state: SettingsState,
        phone: PushDevice?,
    ): List<NotificationRow> =
        state.kinds.map { kind ->
            NotificationRow(
                kind = kind,
                everywhere = state.isOn(kind.everywhereKey),
                mail = kind.mailKey?.let(state::isOn),
                phoneTick =
                    if (phone != null &&
                        PushDeviceKind.Android in kind.reaches
                    ) {
                        kind.id !in phone.mutedChannels
                    } else {
                        null
                    },
            )
        }

    /** Whether every kind is off everywhere, so that no push and no mail reaches anyone. */
    fun reachesNothing(rows: List<NotificationRow>): Boolean = rows.isNotEmpty() && rows.none { it.everywhere }
}

/** One kind's tick on one device: [ticked] unless the device lists the kind among its unticked ones. */
data class DeviceTick(
    val row: NotificationRow,
    val ticked: Boolean,
)

/** The kinds that can reach [device] (the server's `reaches` names the device kinds), each with the device's tick. */
fun NotificationRows.forDevice(
    rows: List<NotificationRow>,
    device: PushDevice,
): List<DeviceTick> =
    rows
        .filter { device.kind in it.kind.reaches }
        .map { DeviceTick(it, it.kind.id !in device.mutedChannels) }
