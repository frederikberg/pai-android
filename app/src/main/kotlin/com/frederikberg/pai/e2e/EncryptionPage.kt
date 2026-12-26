package com.frederikberg.pai.e2e

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.e2e.E2EProblem
import com.frederikberg.pai.kit.e2e.E2EState
import com.frederikberg.pai.kit.e2e.ServerKey
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.settings.KeyBlock
import com.frederikberg.pai.settings.KeyDialog
import com.frederikberg.pai.settings.PageIntro
import com.frederikberg.pai.settings.SettingsPageFrame
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.flow.drop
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
    PageIntro(stringResource(R.string.e2e_intro))
    state.problem?.let {
        NoticeCard(
            stringResource(if (state.unfinished) it.unfinishedWords else it.words),
            Modifier.padding(vertical = 4.dp).testTag(EncryptionTags.PROBLEM),
            hue = PaiHue.Red,
        )
    }
    when {
        state.onPhone -> OnPhone(state, onCopy, onReveal, onHide, onForget)
        state.server == ServerKey.Exists -> EnterKey(state.busy, onEnter, onTyping)
        // Why it is not finished is said once: by the message of the step just taken, or by the page.
        state.unfinished ->
            NoKey(
                stringResource(R.string.e2e_unfinished).takeIf { state.problem == null },
                stringResource(R.string.e2e_finish),
                state.busy,
                onCreate,
            )
        state.server == ServerKey.None ->
            NoKey(stringResource(R.string.e2e_none_text), stringResource(R.string.e2e_create), state.busy, onCreate)
        state.loadFailed ->
            NoticeCard(
                stringResource(R.string.e2e_check_failed),
                hue = PaiHue.Red,
                action = NoticeAction(stringResource(R.string.e2e_retry), onRetry),
            )
        else -> LoadingText()
    }
    state.justCreated?.let { NewKeyDialog(it, onCopy, onSaved) }
}

@Composable
private fun NoKey(
    text: String?,
    action: String,
    busy: Boolean,
    onCreate: () -> Unit,
) {
    SectionLabel(stringResource(R.string.e2e_none_title), inset = 4.dp)
    if (text != null) PageIntro(text)
    PaiButton(
        action,
        onCreate,
        Modifier.padding(top = 12.dp).fillMaxWidth().testTag(EncryptionTags.CREATE),
        enabled = !busy,
    )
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
    SectionLabel(stringResource(R.string.e2e_on_phone_title), inset = 4.dp)
    PageIntro(stringResource(R.string.e2e_on_phone_text))
    val context = LocalContext.current
    parseIsoInstant(state.createdAt)?.let {
        PageIntro(stringResource(R.string.e2e_created, PaiTime.inSentence(context, it)))
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val shown = state.shown
        if (shown != null) {
            KeyBlock(shown)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaiButton(
                    stringResource(R.string.e2e_copy),
                    { onCopy(shown) },
                    style = PaiButtonStyle.Tonal,
                    icon = PaiIcons.contentCopy,
                )
                PaiButton(stringResource(R.string.e2e_hide), onHide, style = PaiButtonStyle.Text)
            }
        } else {
            PaiButton(
                stringResource(R.string.e2e_reveal),
                onReveal,
                Modifier.testTag(EncryptionTags.REVEAL),
                style = PaiButtonStyle.Tonal,
                icon = PaiIcons.visibility,
            )
        }
        PaiButton(
            stringResource(R.string.e2e_forget),
            { confirming = true },
            Modifier.testTag(EncryptionTags.FORGET),
            style = PaiButtonStyle.Danger,
        )
    }
    PageIntro(stringResource(R.string.e2e_sign_out_note), Modifier.padding(top = 12.dp))
    if (confirming) {
        PaiDialog(
            title = stringResource(R.string.e2e_forget_title),
            text = stringResource(R.string.e2e_forget_text),
            confirm = stringResource(R.string.e2e_forget),
            dismiss = stringResource(R.string.e2e_cancel),
            onConfirm = {
                confirming = false
                onForget()
            },
            onDismiss = { confirming = false },
            confirmModifier = Modifier.testTag(EncryptionTags.FORGET_CONFIRM),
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
    val typed = remember { TextFieldState() }
    var visible by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val problemShown by rememberUpdatedState(onTyping)
    LaunchedEffect(typed) { snapshotFlow { typed.text.toString() }.drop(1).collect { problemShown() } }
    SectionLabel(stringResource(R.string.e2e_enter_title), inset = 4.dp)
    PageIntro(stringResource(R.string.e2e_enter_text))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PaiField(
            state = typed,
            placeholder = "pai-key-v1.…",
            label = stringResource(R.string.e2e_key_field),
            modifier = Modifier.semantics { contentType = ContentType.Password }.testTag(EncryptionTags.KEY_FIELD),
            secure = !visible,
            textStyle = PaiType.mono,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
        PaiButton(
            stringResource(R.string.e2e_use_key),
            { onEnter(typed.text.toString()) },
            Modifier.fillMaxWidth().testTag(EncryptionTags.USE_KEY),
            enabled = typed.text.isNotBlank() && !busy,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaiButton(
                stringResource(R.string.e2e_paste),
                { clipboard.getText()?.text?.let { typed.setTextAndPlaceCursorAtEnd(it.trim()) } },
                style = PaiButtonStyle.Soft,
                icon = PaiIcons.contentPaste,
            )
            PaiButton(
                stringResource(if (visible) R.string.e2e_hide_typed else R.string.e2e_show_typed),
                { visible = !visible },
                style = PaiButtonStyle.Text,
            )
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
    KeyDialog(
        title = stringResource(R.string.e2e_saved_title),
        done = stringResource(R.string.e2e_done),
        doneEnabled = saved,
        doneModifier = Modifier.testTag(EncryptionTags.DONE),
        onDone = onSaved,
    ) {
        Text(stringResource(R.string.e2e_saved_text), style = PaiType.body2, color = PaiColors.current.on2)
        KeyBlock(key, Modifier.testTag(EncryptionTags.NEW_KEY))
        PaiButton(
            stringResource(R.string.e2e_copy),
            { onCopy(key) },
            Modifier.testTag(EncryptionTags.COPY),
            style = PaiButtonStyle.Tonal,
            icon = PaiIcons.contentCopy,
        )
        Text(stringResource(R.string.e2e_lose_warning), style = PaiType.body2, color = PaiColors.current.red.text)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .toggleable(saved, role = Role.Checkbox) { saved = it }
                    .testTag(EncryptionTags.SAVED),
        ) {
            Checkbox(checked = saved, onCheckedChange = null)
            Text(stringResource(R.string.e2e_saved_check), style = PaiType.body2, color = PaiColors.current.on)
        }
    }
}

/** What went wrong with a key that was made here and that the server has not confirmed. */
private val E2EProblem.unfinishedWords: Int
    get() =
        when (this) {
            E2EProblem.Unreachable -> R.string.e2e_unfinished_unreachable
            E2EProblem.Refused -> R.string.e2e_unfinished_refused
            else -> words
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
