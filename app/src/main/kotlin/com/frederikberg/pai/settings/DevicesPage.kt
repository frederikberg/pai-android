package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.contract.WatchKey
import com.frederikberg.pai.kit.settings.SignInsState
import com.frederikberg.pai.kit.settings.WatchKeysState
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Tag
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType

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

    fun menu(id: String) = "devices-menu-$id"

    fun signIn(id: String) = "devices-sign-in-$id"

    fun signOut(id: String) = "devices-sign-out-$id"

    fun watchKey(id: String) = "devices-watch-key-$id"

    fun revokeKey(id: String) = "devices-revoke-key-$id"
}

/**
 * The person's own phones and browsers, each with a way to sign it out in its menu, and, when [keys] is given, the keys
 * a watch reaches their alarms with. This phone's own sign-in has no sign-out here; Sign out under the person's name
 * ends it properly.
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
    PageIntro(stringResource(R.string.settings_sign_ins_intro))
    if (signIns.rows != null) {
        PageSection(null) { signIns.devices.forEach { SignInRow(it, signIns.busy) { signingOut = it.id } } }
    } else if (signIns.error == null) {
        LoadingText(Modifier.testTag(DevicesTags.SIGN_INS_LOADING))
    }
    signIns.error?.let {
        NoticeCard(it, Modifier.padding(top = 8.dp).testTag(DevicesTags.SIGN_INS_ERROR), hue = PaiHue.Red)
    }
    if (signIns.hasActive) {
        PaiButton(
            stringResource(R.string.settings_sign_out_everywhere),
            { confirmingEverywhere = true },
            Modifier.fillMaxWidth().padding(top = 12.dp).testTag(DevicesTags.EVERYWHERE),
            style = PaiButtonStyle.Danger,
            enabled = !signIns.busy,
        )
    }
    if (keys != null) WatchKeysSection(keys, onCreateKey, onRevokeKey, onCopyKey, onKeySeen)

    val target = signIns.devices.firstOrNull { it.id == signingOut }
    if (target != null) {
        PaiDialog(
            title = stringResource(R.string.settings_sign_in_sign_out_title, signInTitle(target)),
            text = stringResource(R.string.settings_sign_in_sign_out_text),
            confirm = stringResource(R.string.settings_sign_in_sign_out),
            dismiss = stringResource(R.string.settings_stay),
            onConfirm = {
                signingOut = null
                onSignOut(target)
            },
            onDismiss = { signingOut = null },
            confirmModifier = Modifier.testTag(DevicesTags.SIGN_OUT_CONFIRM),
        )
    }
    if (confirmingEverywhere) {
        PaiDialog(
            title = stringResource(R.string.settings_sign_out_everywhere),
            text = stringResource(R.string.settings_sign_out_everywhere_text),
            confirm = stringResource(R.string.settings_sign_out_everywhere),
            dismiss = stringResource(R.string.settings_stay),
            onConfirm = {
                confirmingEverywhere = false
                onSignOutEverywhere()
            },
            onDismiss = { confirmingEverywhere = false },
            confirmModifier = Modifier.testTag(DevicesTags.EVERYWHERE_CONFIRM),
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
    val signOut = stringResource(R.string.settings_sign_in_sign_out)
    PaiRow(
        title = title,
        modifier = Modifier.testTag(DevicesTags.signIn(signIn.id)),
        second = signInDetail(signIn),
        leading = {
            PaiIcon(if (signIn.kind == SignInKind.Browser) PaiIcons.language else PaiIcons.smartphone, null)
        },
        marks =
            if (signIn.current) {
                { Tag(stringResource(R.string.settings_this_phone), PaiColors.current.hue(PaiHue.Blue)) }
            } else {
                null
            },
        trailing =
            if (signIn.active && !signIn.current) {
                {
                    MoreButton(Modifier.testTag(DevicesTags.menu(signIn.id))) {
                        Item(
                            signOut,
                            PaiIcons.logout,
                            Modifier.testTag(DevicesTags.signOut(signIn.id)),
                            danger = true,
                            enabled = !busy,
                            onClick = onSignOut,
                        )
                    }
                }
            } else {
                null
            },
    )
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
    val context = LocalContext.current
    if (!signIn.active) {
        val at = parseIsoInstant(signIn.revokedAt)?.let { PaiTime.inSentence(context, it) }
        return if (at == null) {
            stringResource(R.string.settings_sign_in_signed_out_unknown)
        } else {
            stringResource(R.string.settings_sign_in_signed_out, at)
        }
    }
    val seen =
        parseIsoInstant(signIn.lastSeenAt)
            ?.let {
                PaiTime.inSentence(context, it)
            }?.let { stringResource(R.string.settings_sign_in_last_used, it) }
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
    val revoke = stringResource(R.string.settings_watch_key_revoke)
    SectionLabel(stringResource(R.string.settings_watch_keys), inset = 4.dp)
    PageIntro(stringResource(R.string.settings_watch_keys_intro))
    val rows = keys.keys.orEmpty()
    if (rows.isNotEmpty()) {
        PageSection(null) {
            rows.forEach { key ->
                PaiRow(
                    title = key.name,
                    modifier = Modifier.testTag(DevicesTags.watchKey(key.id)),
                    second = stringResource(R.string.settings_watch_key_detail, key.hint, keyUsed(key)),
                    leading = { PaiIcon(PaiIcons.key, null) },
                    trailing = {
                        MoreButton(Modifier.testTag(DevicesTags.menu(key.id))) {
                            Item(
                                revoke,
                                PaiIcons.delete,
                                Modifier.testTag(DevicesTags.revokeKey(key.id)),
                                danger = true,
                                enabled = !keys.busy,
                            ) { revoking = key.id }
                        }
                    },
                )
            }
        }
    }
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (naming) {
            PaiField(
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.settings_watch_key_name_hint),
                modifier = Modifier.focusWhenShown().testTag(DevicesTags.NEW_KEY_NAME),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaiButton(
                    stringResource(R.string.settings_watch_key_create),
                    {
                        naming = false
                        onCreate(name)
                    },
                    Modifier.testTag(DevicesTags.NEW_KEY_CREATE),
                    enabled = name.isNotBlank() && !keys.busy,
                )
                PaiButton(stringResource(R.string.signin_cancel), { naming = false }, style = PaiButtonStyle.Text)
            }
        } else {
            PaiButton(
                stringResource(R.string.settings_watch_key_new),
                {
                    name = ""
                    naming = true
                },
                Modifier.testTag(DevicesTags.NEW_KEY),
                style = PaiButtonStyle.Tonal,
                icon = PaiIcons.add,
                enabled = keys.keys != null && !keys.busy,
            )
        }
    }
    keys.error?.let { NoticeCard(it, Modifier.testTag(DevicesTags.KEYS_ERROR), hue = PaiHue.Red) }
    val doomed = rows.firstOrNull { it.id == revoking }
    if (doomed != null) {
        PaiDialog(
            title = stringResource(R.string.settings_watch_key_revoke_title, doomed.name),
            text = stringResource(R.string.settings_watch_key_revoke_text),
            confirm = revoke,
            dismiss = stringResource(R.string.settings_stay),
            onConfirm = {
                revoking = null
                onRevoke(doomed)
            },
            onDismiss = { revoking = null },
            confirmModifier = Modifier.testTag(DevicesTags.REVOKE_KEY_CONFIRM),
        )
    }
    keys.justCreated?.let { created ->
        var copied by rememberSaveable { mutableStateOf(false) }
        // Only Done closes it: the plain key is served once, and a tap beside the dialog must not lose it.
        KeyDialog(
            title = stringResource(R.string.settings_watch_key_created_title, created.name),
            done = stringResource(R.string.settings_watch_key_done),
            doneEnabled = true,
            doneModifier = Modifier.testTag(DevicesTags.KEY_DONE),
            onDone = onSeen,
        ) {
            KeyBlock(created.key, Modifier.testTag(DevicesTags.KEY_PLAIN))
            PaiButton(
                stringResource(if (copied) R.string.settings_watch_key_copied else R.string.settings_watch_key_copy),
                {
                    onCopy(created.key)
                    copied = true
                },
                Modifier.testTag(DevicesTags.KEY_COPY),
                style = PaiButtonStyle.Tonal,
                icon = PaiIcons.contentCopy,
            )
            Text(
                stringResource(R.string.settings_watch_key_created_text),
                style = PaiType.body2,
                color = PaiColors.current.on2,
            )
        }
    }
}

@Composable
private fun keyUsed(key: WatchKey): String {
    val context = LocalContext.current
    return parseIsoInstant(key.lastUsedAt)
        ?.let {
            PaiTime.inSentence(context, it)
        }?.let { stringResource(R.string.settings_watch_key_used, it) }
        ?: stringResource(R.string.settings_watch_key_never_used)
}
