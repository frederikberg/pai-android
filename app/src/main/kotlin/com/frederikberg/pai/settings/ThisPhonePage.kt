package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.feedback.CrashRecord
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

object ThisPhoneTags {
    const val CRASH = "this-phone-crash"
    const val SEND_CRASH = "this-phone-send-crash"
    const val BATTERY = "this-phone-battery"
}

/**
 * This phone itself: the app's version, what it noted when it last closed unexpectedly, and whether Android lets it
 * work in the background.
 */
@Composable
fun ThisPhonePage(
    versionName: String,
    crash: CrashRecord?,
    crashedAt: String?,
    unrestricted: Boolean,
    onSendCrash: (CrashRecord) -> Unit,
    onBattery: () -> Unit,
) {
    var showing by rememberSaveable { mutableStateOf(false) }
    val screen = crash?.screen
    PageSection(null) {
        PaiRow(stringResource(R.string.settings_version), value = versionName)
        PaiRow(
            title = stringResource(R.string.settings_last_crash),
            modifier = Modifier.testTag(ThisPhoneTags.CRASH),
            second =
                when {
                    crash == null -> stringResource(R.string.settings_no_crash)
                    screen.isNullOrBlank() -> crashedAt
                    crashedAt == null -> screen
                    else -> stringResource(R.string.settings_crash_where, crashedAt, screen)
                },
            opens = if (crash == null) RowOpens.Nothing else RowOpens.Place,
            onClick = crash?.let { { showing = true } },
        )
    }
    PageSection(stringResource(R.string.settings_battery), stringResource(R.string.settings_battery_intro)) {
        PaiRow(
            title = stringResource(R.string.settings_battery_row),
            modifier = Modifier.testTag(ThisPhoneTags.BATTERY),
            second =
                stringResource(
                    if (unrestricted) R.string.settings_battery_allowed else R.string.settings_battery_restricted,
                ),
            opens = RowOpens.Place,
            onClick = onBattery,
        )
    }
    if (showing && crash != null) {
        PaiSheet(
            onDismiss = { showing = false },
            title = stringResource(R.string.settings_last_crash),
            subtitle = stringResource(R.string.settings_crash_holds),
            footer = { sheet ->
                PaiButton(
                    stringResource(R.string.settings_crash_send),
                    { sheet.close { onSendCrash(crash) } },
                    Modifier.fillMaxWidth().testTag(ThisPhoneTags.SEND_CRASH),
                )
            },
        ) {
            SelectionContainer {
                Text(
                    crash.text(),
                    style = PaiType.mono,
                    color = PaiColors.current.on,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
    }
}
