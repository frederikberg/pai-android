package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.contract.WatchKey
import com.frederikberg.pai.kit.settings.SignInsState
import com.frederikberg.pai.kit.settings.WatchKeysState
import com.frederikberg.pai.kit.settings.parseIsoInstant

object DevicesTags {
    const val EVERYWHERE = "devices-everywhere"
    const val EVERYWHERE_CONFIRM = "devices-everywhere-confirm"
    const val SIGN_OUT_CONFIRM = "devices-sign-out-confirm"
    const val SIGN_INS_ERROR = "devices-sign-ins-error"
    const val SIGN_INS_LOADING = "devices-sign-ins-loading"
    const val KEYS_ERROR = "devices-keys-error"
    const val NEW_KEY = "devices-new-key"
    const val NEW_KEY_NAME = "devices-new-key-name"
    const val NEW_KEY_CREATE = "devices-new-key-create"
    const val REVOKE_KEY_CONFIRM = "devices-revoke-key-confirm"
    const val KEY_PLAIN = "devices-key-plain"
    const val KEY_COPY = "devices-key-copy"
    const val KEY_DONE = "devices-key-done"

    fun signIn(id: String) = "devices-sign-in-$id"

    fun signOut(id: String) = "devices-sign-out-$id"

    fun watchKey(id: String) = "devices-watch-key-$id"

    fun revokeKey(id: String) = "devices-revoke-key-$id"
}

/**
 * The person's own phones and browsers with a way to sign each one out, and, when [keys] is given,
 * the keys a watch reaches their alarms with. This phone's own sign-in has no sign-out here; Sign
 * out in the settings list ends it properly.
 */
@Composable
fun DevicesPage(
    signIns: SignInsState,
    keys: WatchKeysState?,
    onSignOut: (SignIn) -> Unit,
    onSignOutEverywhere: () -> Unit,
    onCreateKey: (String) -> Unit,
    onRevokeKey: (WatchKey) -> Unit,
    onCopyKey: (String) -> Unit,
    onKeySeen: () -> Unit,
) {
    var signingOut by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmingEverywhere by rememberSaveable { mutableStateOf(false) }
    PageSection(
        title = stringResource(R.string.settings_sign_ins_signed_in),
        scope = null,
        footer = stringResource(R.string.settings_sign_ins_footer),
    ) {
        when {
            signIns.rows != null -> signIns.devices.forEach { SignInRow(it, signIns.busy) { signingOut = it.id } }
            signIns.error == null ->
                Text(
                    stringResource(R.string.settings_loading),
                    modifier = Modifier.testTag(DevicesTags.SIGN_INS_LOADING),
                )
        }
        if (signIns.hasActive) {
            OutlinedButton(
                onClick = { confirmingEverywhere = true },
                enabled = !signIns.busy,
                modifier = Modifier.testTag(DevicesTags.EVERYWHERE),
            ) { Text(stringResource(R.string.settings_sign_out_everywhere), color = MaterialTheme.colorScheme.error) }
        }
        signIns.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(DevicesTags.SIGN_INS_ERROR))
        }
    }
    if (keys != null) WatchKeysSection(keys, onCreateKey, onRevokeKey, onCopyKey, onKeySeen)

    val target = signIns.devices.firstOrNull { it.id == signingOut }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { signingOut = null },
            title = { Text(stringResource(R.string.settings_sign_in_sign_out_title, signInTitle(target))) },
            text = { Text(stringResource(R.string.settings_sign_in_sign_out_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        signingOut = null
                        onSignOut(target)
                    },
                    modifier = Modifier.testTag(DevicesTags.SIGN_OUT_CONFIRM),
                ) { Text(stringResource(R.string.settings_sign_in_sign_out)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { signingOut = null },
                ) { Text(stringResource(R.string.signin_cancel)) }
            },
        )
    }
    if (confirmingEverywhere) {
        AlertDialog(
            onDismissRequest = { confirmingEverywhere = false },
            title = { Text(stringResource(R.string.settings_sign_out_everywhere)) },
            text = { Text(stringResource(R.string.settings_sign_out_everywhere_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingEverywhere = false
                        onSignOutEverywhere()
                    },
                    modifier = Modifier.testTag(DevicesTags.EVERYWHERE_CONFIRM),
                ) { Text(stringResource(R.string.settings_sign_out_everywhere)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingEverywhere = false }) { Text(stringResource(R.string.signin_cancel)) }
            },
        )
    }
}

@Composable
private fun SignInRow(
    signIn: SignIn,
    busy: Boolean,
    onSignOut: () -> Unit,
) {
    val title = signInTitle(signIn)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().testTag(DevicesTags.signIn(signIn.id)),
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
                onClick = onSignOut,
                enabled = !busy,
                modifier = Modifier.testTag(DevicesTags.signOut(signIn.id)),
            ) {
                Text(stringResource(R.string.settings_sign_in_sign_out))
            }
        }
    }
}

/** What a sign-in is called: all browsers share one row, a phone has the name it gave itself, else its client. */
@Composable
private fun signInTitle(signIn: SignIn): String =
    when {
        signIn.kind == SignInKind.Browser -> stringResource(R.string.settings_sign_in_browsers)
        !signIn.name.isNullOrBlank() -> signIn.name.orEmpty()
        !signIn.clientId.isNullOrBlank() -> signIn.clientId.orEmpty()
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

@Composable
private fun WatchKeysSection(
    keys: WatchKeysState,
    onCreate: (String) -> Unit,
    onRevoke: (WatchKey) -> Unit,
    onCopy: (String) -> Unit,
    onSeen: () -> Unit,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var revoking by rememberSaveable { mutableStateOf<String?>(null) }
    PageSection(
        title = stringResource(R.string.settings_watch_keys),
        scope = stringResource(R.string.settings_scope_synced),
        footer = stringResource(R.string.settings_watch_keys_footer),
    ) {
        keys.keys.orEmpty().forEach { key ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().testTag(DevicesTags.watchKey(key.id)),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(key.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.settings_watch_key_detail, key.hint, keyUsed(key)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = { revoking = key.id },
                    enabled = !keys.busy,
                    modifier = Modifier.testTag(DevicesTags.revokeKey(key.id)),
                ) { Text(stringResource(R.string.settings_watch_key_revoke), color = MaterialTheme.colorScheme.error) }
            }
        }
        if (naming) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.settings_watch_key_name_hint)) },
                modifier = Modifier.fillMaxWidth().testTag(DevicesTags.NEW_KEY_NAME),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { naming = false }) { Text(stringResource(R.string.signin_cancel)) }
                OutlinedButton(
                    onClick = {
                        naming = false
                        onCreate(name)
                    },
                    enabled = name.isNotBlank() && !keys.busy,
                    modifier = Modifier.testTag(DevicesTags.NEW_KEY_CREATE),
                ) { Text(stringResource(R.string.settings_watch_key_create)) }
            }
        } else {
            OutlinedButton(
                onClick = {
                    name = ""
                    naming = true
                },
                enabled = keys.keys != null && !keys.busy,
                modifier = Modifier.testTag(DevicesTags.NEW_KEY),
            ) { Text(stringResource(R.string.settings_watch_key_new)) }
        }
        keys.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag(DevicesTags.KEYS_ERROR))
        }
    }
    val doomed = keys.keys.orEmpty().firstOrNull { it.id == revoking }
    if (doomed != null) {
        AlertDialog(
            onDismissRequest = { revoking = null },
            title = { Text(stringResource(R.string.settings_watch_key_revoke_title, doomed.name)) },
            text = { Text(stringResource(R.string.settings_watch_key_revoke_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        revoking = null
                        onRevoke(doomed)
                    },
                    modifier = Modifier.testTag(DevicesTags.REVOKE_KEY_CONFIRM),
                ) { Text(stringResource(R.string.settings_watch_key_revoke)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { revoking = null },
                ) { Text(stringResource(R.string.signin_cancel)) }
            },
        )
    }
    keys.justCreated?.let { created ->
        var copied by rememberSaveable { mutableStateOf(false) }
        // Only Done closes it: the plain key is served once, and a tap beside the dialog must not lose it.
        AlertDialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            title = { Text(stringResource(R.string.settings_watch_key_created_title, created.name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SelectionContainer {
                        Text(
                            created.key,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.testTag(DevicesTags.KEY_PLAIN),
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onCopy(created.key)
                            copied = true
                        },
                        modifier = Modifier.testTag(DevicesTags.KEY_COPY),
                    ) {
                        Text(
                            stringResource(
                                if (copied) R.string.settings_watch_key_copied else R.string.settings_watch_key_copy,
                            ),
                        )
                    }
                    Text(
                        stringResource(R.string.settings_watch_key_created_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = onSeen, modifier = Modifier.testTag(DevicesTags.KEY_DONE)) {
                    Text(stringResource(R.string.settings_watch_key_done))
                }
            },
        )
    }
}

@Composable
private fun keyUsed(key: WatchKey): String =
    parseIsoInstant(key.lastUsedAt)?.shortText()?.let { stringResource(R.string.settings_watch_key_used, it) }
        ?: stringResource(R.string.settings_watch_key_never_used)
