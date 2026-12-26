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
import com.frederikberg.pai.kit.settings.DeviceTick
import com.frederikberg.pai.kit.settings.PausePreset
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import java.time.Instant

object DevicePageTags {
    fun pause(preset: PausePreset) = "device-pause-${preset.name}"

    fun tick(kindId: String) = "device-tick-$kindId"

    const val PAUSED = "device-paused"
    const val RESUME = "device-resume"
    const val SLEEP = "device-sleep"
    const val GONE = "device-gone"
    const val NO_KINDS = "device-no-kinds"
}

/** Pausing a device for a while, or until when it is paused with the way to end that. */
@Composable
fun PauseSection(
    title: String,
    pausedUntil: Instant?,
    onPause: (PausePreset) -> Unit,
    onResume: () -> Unit,
) {
    SectionLabel(title, inset = 4.dp)
    if (pausedUntil != null) {
        PageSection(null) {
            PaiRow(
                title =
                    stringResource(
                        R.string.settings_device_paused_until,
                        PaiTime.inSentence(LocalContext.current, pausedUntil),
                    ),
                modifier = Modifier.testTag(DevicePageTags.PAUSED),
                trailing = {
                    PaiButton(
                        stringResource(R.string.settings_device_resume),
                        onResume,
                        Modifier.testTag(DevicePageTags.RESUME),
                        style = PaiButtonStyle.Tonal,
                    )
                },
            )
        }
    } else {
        PageIntro(stringResource(R.string.settings_device_pause_intro))
        ChipRow {
            PausePreset.entries.forEach { preset ->
                PaiChip(
                    stringResource(preset.label),
                    Modifier.testTag(DevicePageTags.pause(preset)),
                    onClick = { onPause(preset) },
                )
            }
        }
    }
}

/**
 * One of the person's other devices: pause it for a while or resume it, its sleep window as that phone set it (read
 * only here), and a tick per kind that can reach it. A null [device] is one the server no longer lists.
 */
@Composable
fun NotificationDevicePage(
    device: PushDevice?,
    pausedUntil: Instant?,
    ticks: List<DeviceTick>,
    onPause: (PausePreset) -> Unit,
    onResume: () -> Unit,
    onTick: (DeviceTick, Boolean) -> Unit,
) {
    if (device == null) {
        PageIntro(stringResource(R.string.settings_device_gone), Modifier.testTag(DevicePageTags.GONE))
        return
    }
    PauseSection(stringResource(R.string.settings_device_pause), pausedUntil, onPause, onResume)
    device.sleep?.let {
        PageIntro(
            stringResource(R.string.settings_device_sleep, it.start, it.end),
            Modifier.padding(top = 8.dp).testTag(DevicePageTags.SLEEP),
        )
    }
    if (ticks.isEmpty()) {
        PageIntro(
            stringResource(R.string.settings_device_no_kinds),
            Modifier.padding(top = 12.dp).testTag(DevicePageTags.NO_KINDS),
        )
    } else {
        PageSection(
            stringResource(R.string.settings_device_ticks),
            stringResource(R.string.settings_device_ticks_intro),
        ) {
            ticks.forEach { tick ->
                TickRow(
                    label =
                        tick.row.kind.label
                            .ifBlank { tick.row.kind.id },
                    checked = tick.ticked,
                    dimmed = !tick.row.everywhere,
                    onChange = { onTick(tick, it) },
                    tag = DevicePageTags.tick(tick.row.kind.id),
                )
            }
        }
    }
}
