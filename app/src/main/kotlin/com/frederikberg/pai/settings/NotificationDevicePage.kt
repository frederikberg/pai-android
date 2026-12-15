package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.kit.settings.DeviceTick
import com.frederikberg.pai.kit.settings.PausePreset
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

/**
 * One of the person's other devices: pause it for a while or resume it, its sleep window as that
 * phone set it (read only here), and a tick per kind that can reach it. A null [device] is one the
 * server no longer lists.
 */
@OptIn(ExperimentalLayoutApi::class)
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
        Text(
            stringResource(R.string.settings_device_gone),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag(DevicePageTags.GONE),
        )
        return
    }
    PageSection(
        title = stringResource(R.string.settings_device_pause),
        scope = null,
        footer = stringResource(R.string.settings_device_pause_footer),
    ) {
        if (pausedUntil != null) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.settings_device_paused_until, pausedUntil.shortText()),
                    modifier = Modifier.weight(1f).testTag(DevicePageTags.PAUSED),
                )
                OutlinedButton(onClick = onResume, modifier = Modifier.testTag(DevicePageTags.RESUME)) {
                    Text(stringResource(R.string.settings_device_resume))
                }
            }
        } else {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PausePreset.entries.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { onPause(preset) },
                        label = { Text(stringResource(preset.label)) },
                        modifier = Modifier.testTag(DevicePageTags.pause(preset)),
                    )
                }
            }
        }
        device.sleep?.let {
            Text(
                stringResource(R.string.settings_device_sleep, it.start, it.end),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(DevicePageTags.SLEEP),
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PageSection(
            title = stringResource(R.string.settings_device_ticks),
            scope = null,
            footer = stringResource(R.string.settings_device_ticks_footer),
        ) {
            if (ticks.isEmpty()) {
                Text(
                    stringResource(R.string.settings_device_no_kinds),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(DevicePageTags.NO_KINDS),
                )
            }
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
