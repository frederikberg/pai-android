package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.platform.ThemeChoice
import com.frederikberg.pai.start.AppTile

object AppearanceTags {
    fun theme(choice: ThemeChoice) = "appearance-theme-${choice.name}"

    fun moveUp(appId: String) = "appearance-app-up-$appId"

    fun moveDown(appId: String) = "appearance-app-down-$appId"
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
                    modifier = Modifier.testTag(AppearanceTags.theme(choice)),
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
                        modifier = Modifier.testTag(AppearanceTags.moveUp(entry.id)),
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowUp,
                            contentDescription = stringResource(R.string.settings_app_move_up, label),
                        )
                    }
                    IconButton(
                        onClick = { onMoveApp(index, false) },
                        enabled = index < entries.lastIndex,
                        modifier = Modifier.testTag(AppearanceTags.moveDown(entry.id)),
                    ) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.settings_app_move_down, label),
                        )
                    }
                }
            }
        }
    }
}
