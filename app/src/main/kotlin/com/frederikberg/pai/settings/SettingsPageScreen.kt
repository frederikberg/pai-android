package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.settings.PausePreset
import com.frederikberg.pai.kit.settings.PushDevicesState
import com.frederikberg.pai.kit.settings.SettingField
import com.frederikberg.pai.platform.ThemeChoice
import com.frederikberg.pai.start.AppTile
import java.time.Instant

object SettingsPageTags {
    const val REFUSAL = "settings-refusal"
    const val LOADING = "settings-loading"
    const val RETRY = "settings-retry"

    fun theme(choice: ThemeChoice) = "settings-theme-${choice.name}"

    fun moveUp(appId: String) = "settings-app-up-$appId"

    fun moveDown(appId: String) = "settings-app-down-$appId"

    fun pause(deviceId: String) = "settings-device-pause-$deviceId"

    fun resume(deviceId: String) = "settings-device-resume-$deviceId"

    fun preset(preset: PausePreset) = "settings-preset-${preset.name}"
}

/** The frame of one settings page: title, Back, and the last refused write shown above what was being edited. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPageFrame(
    title: String,
    refusal: String?,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            refusal?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag(SettingsPageTags.REFUSAL),
                )
            }
            Column(
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
    }
}

/** A titled group of rows; [scope] says whose the choice is, [footer] what it does. */
@Composable
fun PageSection(
    title: String,
    scope: String?,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (scope == null) title else "$title · $scope",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
        footer?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** What a page that reads the registry shows before the server has answered, or when it cannot. */
@Composable
fun RegistryPlaceholder(
    loaded: Boolean,
    loadError: String?,
    onRetry: () -> Unit,
) {
    if (loaded) return
    if (loadError == null) {
        Text(stringResource(R.string.settings_loading), modifier = Modifier.testTag(SettingsPageTags.LOADING))
    } else {
        Text(stringResource(R.string.settings_load_failed, loadError), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRetry, modifier = Modifier.testTag(SettingsPageTags.RETRY)) {
            Text(stringResource(R.string.settings_retry))
        }
    }
}

/** What reaches the person: the registry's switches for it, this phone's own section, and the other devices. */
@Composable
fun NotificationsPage(
    fields: List<SettingField>,
    reachesNoDevice: Boolean,
    devices: PushDevicesState,
    pausedUntil: (PushDevice) -> Instant?,
    onWrite: RegistryWrite,
    onPause: (PushDevice, PausePreset) -> Unit,
    onResume: (PushDevice) -> Unit,
    thisPhone: @Composable () -> Unit,
) {
    if (fields.isNotEmpty()) {
        PageSection(
            title = stringResource(R.string.settings_notifications_reach),
            scope = stringResource(R.string.settings_scope_synced),
            footer =
                stringResource(R.string.settings_notifications_footer) +
                    if (reachesNoDevice) " " + stringResource(R.string.settings_notifications_none) else "",
        ) { RegistryRows(fields, onWrite) }
    }
    thisPhone()
    if (devices.others.isNotEmpty()) {
        PageSection(
            title = stringResource(R.string.settings_other_devices),
            scope = stringResource(R.string.settings_scope_synced),
        ) {
            devices.others.forEach { OtherDeviceRow(it, pausedUntil(it), devices.busy, onPause, onResume) }
        }
    }
    devices.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun OtherDeviceRow(
    device: PushDevice,
    pausedUntil: Instant?,
    busy: Boolean,
    onPause: (PushDevice, PausePreset) -> Unit,
    onResume: (PushDevice) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(device.name.ifBlank { stringResource(R.string.settings_sign_in_phone_app) }, style = MaterialTheme.typography.bodyLarge)
            Text(
                deviceDetail(device, pausedUntil),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pausedUntil != null) {
            TextButton(
                onClick = { onResume(device) },
                enabled = !busy,
                modifier = Modifier.testTag(SettingsPageTags.resume(device.id)),
            ) { Text(stringResource(R.string.settings_device_resume)) }
        } else {
            TextButton(
                onClick = { menu = true },
                enabled = !busy,
                modifier = Modifier.testTag(SettingsPageTags.pause(device.id)),
            ) { Text(stringResource(R.string.settings_device_pause)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                PausePreset.entries.forEach { preset ->
                    DropdownMenuItem(
                        text = { Text(stringResource(preset.label)) },
                        onClick = {
                            menu = false
                            onPause(device, preset)
                        },
                        modifier = Modifier.testTag(SettingsPageTags.preset(preset)),
                    )
                }
            }
        }
    }
}

@Composable
private fun deviceDetail(
    device: PushDevice,
    pausedUntil: Instant?,
): String =
    when {
        pausedUntil != null -> stringResource(R.string.settings_device_paused_until, pausedUntil.shortText())
        !device.pushEnabled -> stringResource(R.string.settings_device_push_off)
        device.sleep != null -> stringResource(R.string.settings_device_sleep, device.sleep!!.start, device.sleep!!.end)
        else -> stringResource(R.string.settings_device_push_on)
    }

/** Theme, which is this phone's own, and the order of the person's apps, which is the same on every device. */
@Composable
fun AppearancePage(
    theme: ThemeChoice,
    onTheme: (ThemeChoice) -> Unit,
    arranged: AppOrder.Arranged?,
    onMoveApp: (index: Int, up: Boolean) -> Unit,
) {
    PageSection(stringResource(R.string.settings_theme), stringResource(R.string.settings_scope_this_phone)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemeChoice.entries.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = theme == choice,
                    onClick = { onTheme(choice) },
                    shape = SegmentedButtonDefaults.itemShape(index, ThemeChoice.entries.size),
                    modifier = Modifier.testTag(SettingsPageTags.theme(choice)),
                ) { Text(stringResource(choice.label)) }
            }
        }
    }
    if (arranged != null) {
        PageSection(
            stringResource(R.string.settings_app_order),
            stringResource(R.string.settings_scope_synced),
            stringResource(R.string.settings_app_order_footer),
        ) {
            val entries = arranged.all
            entries.forEachIndexed { index, entry ->
                val label = AppTile.of(entry.id)?.label?.let { stringResource(it) } ?: return@forEachIndexed
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    IconButton(
                        onClick = { onMoveApp(index, true) },
                        enabled = index > 0,
                        modifier = Modifier.testTag(SettingsPageTags.moveUp(entry.id)),
                    ) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.settings_app_move_up, label))
                    }
                    IconButton(
                        onClick = { onMoveApp(index, false) },
                        enabled = index < entries.lastIndex,
                        modifier = Modifier.testTag(SettingsPageTags.moveDown(entry.id)),
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.settings_app_move_down, label))
                    }
                }
            }
        }
    }
}
