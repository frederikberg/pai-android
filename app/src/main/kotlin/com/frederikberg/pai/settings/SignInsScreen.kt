package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.kit.settings.SignInsState
import com.frederikberg.pai.kit.settings.parseIsoInstant

object SignInsTags {
    const val SIGN_OUT_EVERYWHERE = "sign-ins-everywhere"
    const val CONFIRM_EVERYWHERE = "sign-ins-everywhere-confirm"
    const val ERROR = "sign-ins-error"
    const val LOADING = "sign-ins-loading"

    fun row(id: String) = "sign-in-$id"

    fun signOut(id: String) = "sign-in-sign-out-$id"
}

/**
 * The phones and browsers signed in as the person. This phone's own sign-in is marked and has no
 * sign-out of its own: Sign out in Settings ends it properly. A signed-out row stays listed with when.
 */
@Composable
fun SignInsScreen(
    state: SignInsState,
    onSignOut: (SignIn) -> Unit,
    onSignOutEverywhere: () -> Unit,
    onBack: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    SettingsPageFrame(stringResource(R.string.settings_sign_ins_title), refusal = null, onBack = onBack) {
        Text(
            stringResource(R.string.settings_sign_ins_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.rows == null) {
            if (state.error == null) {
                Text(stringResource(R.string.settings_loading), modifier = Modifier.testTag(SignInsTags.LOADING))
            }
        } else {
            PageSection(stringResource(R.string.settings_sign_ins_signed_in), scope = null) {
                state.devices.forEach { SignInRow(it, state.busy, onSignOut) }
            }
            if (state.hasActive) {
                OutlinedButton(
                    onClick = { confirming = true },
                    enabled = !state.busy,
                    modifier = Modifier.testTag(SignInsTags.SIGN_OUT_EVERYWHERE),
                ) { Text(stringResource(R.string.settings_sign_out_everywhere), color = MaterialTheme.colorScheme.error) }
            }
        }
        state.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(SignInsTags.ERROR))
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.settings_sign_out_everywhere)) },
            text = { Text(stringResource(R.string.settings_sign_out_everywhere_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onSignOutEverywhere()
                    },
                    modifier = Modifier.testTag(SignInsTags.CONFIRM_EVERYWHERE),
                ) { Text(stringResource(R.string.settings_sign_out_everywhere)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.signin_cancel)) }
            },
        )
    }
}

@Composable
private fun SignInRow(
    signIn: SignIn,
    busy: Boolean,
    onSignOut: (SignIn) -> Unit,
) {
    val title = signInTitle(signIn)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().testTag(SignInsTags.row(signIn.id)),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (signIn.current) stringResource(R.string.settings_sign_in_this_phone, title) else title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                signInDetail(signIn),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (signIn.active && !signIn.current) {
            TextButton(
                onClick = { onSignOut(signIn) },
                enabled = !busy,
                modifier = Modifier.testTag(SignInsTags.signOut(signIn.id)),
            ) { Text(stringResource(R.string.settings_sign_in_sign_out)) }
        }
    }
}

/** What a sign-in is called: the name its device gave itself, else its client, else what kind it is. */
@Composable
private fun signInTitle(signIn: SignIn): String =
    when {
        signIn.kind == SignInKind.Browser -> stringResource(R.string.settings_sign_in_browsers)
        !signIn.name.isNullOrBlank() -> signIn.name!!
        !signIn.clientId.isNullOrBlank() -> signIn.clientId!!
        signIn.kind == SignInKind.Machine -> stringResource(R.string.settings_sign_in_machine)
        else -> stringResource(R.string.settings_sign_in_phone_app)
    }

@Composable
private fun signInDetail(signIn: SignIn): String {
    if (!signIn.active) {
        val at = parseIsoInstant(signIn.revokedAt)?.shortText()
        return if (at == null) {
            stringResource(R.string.settings_sign_in_signed_out_unknown)
        } else {
            stringResource(R.string.settings_sign_in_signed_out, at)
        }
    }
    val seen =
        parseIsoInstant(signIn.lastSeenAt)?.shortText()?.let { stringResource(R.string.settings_sign_in_last_used, it) }
            ?: stringResource(R.string.settings_sign_in_not_used)
    val agent = signIn.userAgent
    return if (signIn.kind == SignInKind.Browser && !agent.isNullOrBlank()) {
        stringResource(R.string.settings_sign_in_detail, seen, agent)
    } else {
        seen
    }
}
