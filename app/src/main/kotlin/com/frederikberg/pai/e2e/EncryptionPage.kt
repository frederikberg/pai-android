package com.frederikberg.pai.e2e

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.e2e.E2EProblem
import com.frederikberg.pai.kit.e2e.E2EState
import com.frederikberg.pai.kit.e2e.ServerKey
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.settings.PageSection
import com.frederikberg.pai.settings.SettingsPageFrame
import com.frederikberg.pai.settings.shortText
import kotlinx.coroutines.launch

object EncryptionTags {
    const val CREATE = "e2e-create"
    const val KEY_FIELD = "e2e-key-field"
    const val USE_KEY = "e2e-use-key"
    const val PROBLEM = "e2e-problem"
    const val NEW_KEY = "e2e-new-key"
    const val COPY = "e2e-copy"
    const val SAVED = "e2e-saved"
    const val DONE = "e2e-done"
    const val REVEAL = "e2e-reveal"
    const val FORGET = "e2e-forget"
    const val FORGET_CONFIRM = "e2e-forget-confirm"
}

/** Settings > Encryption wired to the person's key store. Steps run in the app's scope, so leaving mid-step loses nothing. */
@Composable
fun EncryptionRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.e2eStore(connection) }
    val state by store.state.collectAsState()
    val context = LocalContext.current
    val copied = stringResource(R.string.e2e_copied)
    LaunchedEffect(Unit) { store.load() }
    // A key shown on request goes away with the page.
    DisposableEffect(store) { onDispose(store::hide) }
    SettingsPageFrame(stringResource(R.string.e2e_title), refusal = null, onBack = onBack) {
        EncryptionPage(
            state = state,
            onCreate = { graph.appScope.launch { store.create() } },
            onEnter = { graph.appScope.launch { store.enter(it) } },
            onCopy = {
                copySecret(context, it)
                graph.notices.show(copied)
            },
            onSaved = store::acknowledgeCreated,
            onReveal = store::reveal,
            onHide = store::hide,
            onForget = { graph.appScope.launch { store.forget() } },
            onRetry = { graph.appScope.launch { store.load() } },
            onTyping = store::problemShown,
        )
    }
}

/** Puts the key on the clipboard marked sensitive, so the system's paste preview does not show it. */
private fun copySecret(
    context: Context,
    text: String,
) {
    val clip = ClipData.newPlainText(context.getString(R.string.e2e_key_field), text)
    val sensitive =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ClipDescription.EXTRA_IS_SENSITIVE
        } else {
            "android.content.extra.IS_SENSITIVE"
        }
    clip.description.extras = PersistableBundle().apply { putBoolean(sensitive, true) }
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(clip)
}

/**
 * The person's key, in plain words: what encryption does, then one of making a key, entering it on this
 * phone, or (when the phone has it) seeing it again and removing it. A key made here is shown once in a dialog
 * only Done closes, after the person says it is saved.
 */
@Composable
fun EncryptionPage(
    state: E2EState,
    onCreate: () -> Unit,
    onEnter: (String) -> Unit,
    onCopy: (String) -> Unit,
    onSaved: () -> Unit,
    onReveal: () -> Unit,
    onHide: () -> Unit,
    onForget: () -> Unit,
    onRetry: () -> Unit,
    onTyping: () -> Unit,
) {
    Text(stringResource(R.string.e2e_intro), style = MaterialTheme.typography.bodyLarge)
    state.problem?.let {
        Text(
            stringResource(it.words),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag(EncryptionTags.PROBLEM),
        )
    }
    when {
        state.onPhone -> OnPhone(state, onCopy, onReveal, onHide, onForget)
        state.server == ServerKey.Exists -> EnterKey(state.busy, onEnter, onTyping)
        state.unfinished ->
            PageSection(stringResource(R.string.e2e_none_title), scope = null) {
                Text(stringResource(R.string.e2e_unfinished))
                Button(onClick = onCreate, enabled = !state.busy, modifier = Modifier.testTag(EncryptionTags.CREATE)) {
                    Text(stringResource(R.string.e2e_finish))
                }
            }
        state.server == ServerKey.None ->
            PageSection(stringResource(R.string.e2e_none_title), scope = null) {
                Text(stringResource(R.string.e2e_none_text))
                Button(onClick = onCreate, enabled = !state.busy, modifier = Modifier.testTag(EncryptionTags.CREATE)) {
                    Text(stringResource(R.string.e2e_create))
                }
            }
        state.loadFailed -> {
            Text(stringResource(R.string.e2e_check_failed), color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.e2e_retry)) }
        }
        else -> Text(stringResource(R.string.e2e_checking))
    }
    state.justCreated?.let { NewKeyDialog(it, onCopy, onSaved) }
}

@Composable
private fun OnPhone(
    state: E2EState,
    onCopy: (String) -> Unit,
    onReveal: () -> Unit,
    onHide: () -> Unit,
    onForget: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    PageSection(
        stringResource(R.string.e2e_on_phone_title),
        scope = null,
        footer = stringResource(R.string.e2e_sign_out_note),
    ) {
        Text(stringResource(R.string.e2e_on_phone_text))
        parseIsoInstant(state.createdAt)?.let {
            Text(
                stringResource(R.string.e2e_created, it.shortText()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val shown = state.shown
        if (shown != null) {
            SelectionContainer { Text(shown, fontFamily = FontFamily.Monospace) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onCopy(shown) }) { Text(stringResource(R.string.e2e_copy)) }
                TextButton(onClick = onHide) { Text(stringResource(R.string.e2e_hide)) }
            }
        } else {
            OutlinedButton(onClick = onReveal, modifier = Modifier.testTag(EncryptionTags.REVEAL)) {
                Text(stringResource(R.string.e2e_reveal))
            }
        }
        TextButton(onClick = { confirming = true }, modifier = Modifier.testTag(EncryptionTags.FORGET)) {
            Text(stringResource(R.string.e2e_forget), color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.e2e_forget_title)) },
            text = { Text(stringResource(R.string.e2e_forget_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onForget()
                    },
                    modifier = Modifier.testTag(EncryptionTags.FORGET_CONFIRM),
                ) { Text(stringResource(R.string.e2e_forget), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirming = false },
                ) { Text(stringResource(R.string.e2e_cancel)) }
            },
        )
    }
}

@Composable
private fun EnterKey(
    busy: Boolean,
    onEnter: (String) -> Unit,
    onTyping: () -> Unit,
) {
    // The typed key is not kept in saved state: a half-typed secret is retyped rather than written to disk.
    var text by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    PageSection(stringResource(R.string.e2e_enter_title), scope = null) {
        Text(stringResource(R.string.e2e_enter_text))
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                onTyping()
            },
            label = { Text(stringResource(R.string.e2e_key_field)) },
            placeholder = { Text("pai-key-v1.…") },
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.Password }
                    .testTag(EncryptionTags.KEY_FIELD),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = { onEnter(text) },
                enabled = text.isNotBlank() && !busy,
                modifier = Modifier.testTag(EncryptionTags.USE_KEY),
            ) { Text(stringResource(R.string.e2e_use_key)) }
            OutlinedButton(onClick = {
                clipboard.getText()?.text?.let {
                    text = it.trim()
                    onTyping()
                }
            }) { Text(stringResource(R.string.e2e_paste)) }
            TextButton(onClick = { visible = !visible }) {
                Text(stringResource(if (visible) R.string.e2e_hide_typed else R.string.e2e_show_typed))
            }
        }
    }
}

@Composable
private fun NewKeyDialog(
    key: String,
    onCopy: (String) -> Unit,
    onSaved: () -> Unit,
) {
    var saved by rememberSaveable { mutableStateOf(false) }
    // Only Done closes it, and only once the person says the key is saved: there is no way to recover a lost key.
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.e2e_saved_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.e2e_saved_text))
                SelectionContainer {
                    Text(key, fontFamily = FontFamily.Monospace, modifier = Modifier.testTag(EncryptionTags.NEW_KEY))
                }
                OutlinedButton(onClick = { onCopy(key) }, modifier = Modifier.testTag(EncryptionTags.COPY)) {
                    Text(stringResource(R.string.e2e_copy))
                }
                Text(stringResource(R.string.e2e_lose_warning), color = MaterialTheme.colorScheme.error)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { saved = !saved }.testTag(EncryptionTags.SAVED),
                ) {
                    Checkbox(checked = saved, onCheckedChange = { saved = it })
                    Text(stringResource(R.string.e2e_saved_check))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSaved, enabled = saved, modifier = Modifier.testTag(EncryptionTags.DONE)) {
                Text(stringResource(R.string.e2e_done))
            }
        },
    )
}

private val E2EProblem.words: Int
    get() =
        when (this) {
            E2EProblem.NotAKey -> R.string.e2e_problem_not_a_key
            E2EProblem.Incomplete -> R.string.e2e_problem_incomplete
            E2EProblem.WrongCharacter -> R.string.e2e_problem_wrong_character
            E2EProblem.NotYours -> R.string.e2e_problem_not_yours
            E2EProblem.NoKeyYet -> R.string.e2e_problem_no_key_yet
            E2EProblem.AlreadyExists -> R.string.e2e_problem_already_exists
            E2EProblem.Damaged -> R.string.e2e_problem_damaged
            E2EProblem.Unreachable -> R.string.e2e_problem_unreachable
            E2EProblem.Refused -> R.string.e2e_problem_refused
        }
