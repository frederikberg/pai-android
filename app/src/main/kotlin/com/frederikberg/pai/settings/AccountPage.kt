package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiRow

object AccountTags {
    const val SIGN_OUT = "account-sign-out"
    const val CONFIRM_SIGN_OUT = "account-sign-out-confirm"
}

/** Who is signed in, where, and the way out. */
@Composable
fun AccountPage(
    serverUrl: String,
    me: MeResponse?,
    isOwner: Boolean,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    SettingsPageFrame(stringResource(R.string.settings_account_title), refusal = null, onBack = onBack) {
        PersonCard(serverUrl, me, isOwner)
        PageSection(null, modifier = Modifier.padding(top = 12.dp)) {
            me?.personName()?.let { PaiRow(stringResource(R.string.settings_signed_in_as), second = it) }
            PaiRow(stringResource(R.string.settings_server), second = serverUrl)
        }
        PaiButton(
            stringResource(R.string.settings_sign_out),
            { confirming = true },
            Modifier.fillMaxWidth().padding(top = 20.dp).testTag(AccountTags.SIGN_OUT),
            style = PaiButtonStyle.Danger,
        )
    }
    if (confirming) {
        PaiDialog(
            title = stringResource(R.string.settings_sign_out_title),
            text = stringResource(R.string.settings_sign_out_text),
            confirm = stringResource(R.string.settings_sign_out),
            dismiss = stringResource(R.string.settings_stay),
            onConfirm = {
                confirming = false
                onSignOut()
            },
            onDismiss = { confirming = false },
            confirmModifier = Modifier.testTag(AccountTags.CONFIRM_SIGN_OUT),
        )
    }
}
