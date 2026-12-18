package com.frederikberg.pai.sessions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.SessionActionRules
import com.frederikberg.pai.kit.sessions.SessionRows
import kotlinx.coroutines.launch

/** What the session actions ask of the rest of the app; each call is one action on one session. */
class SessionActionCallbacks(
    val onTogglePin: (Session) -> Unit = {},
    val onClose: (Session) -> Unit = {},
    val onCompactAndClose: (Session) -> Unit = {},
    val onDelete: (Session) -> Unit = {},
    val onResume: (Session) -> Unit = {},
    /** Sets whether the session's new pictures go as the text OCR reads from them. */
    val onImagesAsText: (Session, Boolean) -> Unit = { _, _ -> },
    /** Saves a name; answers null when saved, or the message to show beside the field. */
    val onRename: suspend (Session, String, Boolean) -> String? = { _, _, _ -> null },
)

/** An action that needs the person's yes before it runs. */
sealed interface SessionConfirmation {
    val session: Session

    data class Close(
        override val session: Session,
    ) : SessionConfirmation

    data class Delete(
        override val session: Session,
    ) : SessionConfirmation
}

/** The menu of one session: only the actions that can work for it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionActionsSheet(
    session: Session,
    callbacks: SessionActionCallbacks,
    onRename: () -> Unit,
    onConfirm: (SessionConfirmation) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.testTag(SessionsTags.ACTIONS)) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                SessionRows.title(session) ?: stringResource(R.string.sessions_untitled),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Entry(R.string.sessions_action_rename, SessionsTags.ACTION_RENAME) {
                onDismiss()
                onRename()
            }
            Entry(
                if (session.pinnedAt == null) R.string.sessions_action_pin else R.string.sessions_action_unpin,
                SessionsTags.ACTION_PIN,
            ) {
                onDismiss()
                callbacks.onTogglePin(session)
            }
            Entry(
                if (session.imagesAsText) {
                    R.string.sessions_action_pictures_as_text_on
                } else {
                    R.string.sessions_action_pictures_as_text_off
                },
                SessionsTags.ACTION_PICTURES_AS_TEXT,
            ) {
                onDismiss()
                callbacks.onImagesAsText(session, !session.imagesAsText)
            }
            if (SessionActionRules.canResume(session)) {
                Entry(R.string.sessions_action_resume, SessionsTags.ACTION_RESUME) {
                    onDismiss()
                    callbacks.onResume(session)
                }
            }
            if (SessionActionRules.canCompactAndClose(session)) {
                Entry(R.string.sessions_action_compact, SessionsTags.ACTION_COMPACT) {
                    onDismiss()
                    callbacks.onCompactAndClose(session)
                }
            }
            if (SessionActionRules.canClose(session)) {
                Entry(
                    if (SessionActionRules.closeDeletes(
                            session,
                        )
                    ) {
                        R.string.sessions_action_close_delete
                    } else {
                        R.string.sessions_action_close
                    },
                    SessionsTags.ACTION_CLOSE,
                ) {
                    onDismiss()
                    onConfirm(SessionConfirmation.Close(session))
                }
            }
            if (SessionActionRules.canDelete(session)) {
                Entry(R.string.sessions_action_delete, SessionsTags.ACTION_DELETE, destructive = true) {
                    onDismiss()
                    onConfirm(SessionConfirmation.Delete(session))
                }
            }
        }
    }
}

@Composable
private fun Entry(
    label: Int,
    tag: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.bodyLarge,
        color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .fillMaxWidth()
                .testTag(tag)
                .clickable(onClick = onClick)
                .padding(horizontal = 24.dp, vertical = 14.dp),
    )
}

/** Asks before closing or deleting; a close that deletes (no-memory) and a delete say what they do. */
@Composable
fun SessionConfirmDialog(
    confirmation: SessionConfirmation,
    callbacks: SessionActionCallbacks,
    onDismiss: () -> Unit,
) {
    val session = confirmation.session
    val title = SessionRows.title(session) ?: stringResource(R.string.sessions_untitled)
    val (heading, text, action) =
        when (confirmation) {
            is SessionConfirmation.Close ->
                if (SessionActionRules.closeDeletes(session)) {
                    Triple(
                        R.string.sessions_close_delete_title,
                        stringResource(R.string.sessions_close_delete_text),
                        R.string.sessions_action_close_delete,
                    )
                } else {
                    Triple(
                        R.string.sessions_close_title,
                        stringResource(R.string.sessions_close_text),
                        R.string.sessions_confirm_close,
                    )
                }
            is SessionConfirmation.Delete ->
                Triple(
                    R.string.sessions_delete_title,
                    stringResource(R.string.sessions_delete_text, title),
                    R.string.sessions_confirm_delete,
                )
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(heading)) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    when (confirmation) {
                        is SessionConfirmation.Close -> callbacks.onClose(session)
                        is SessionConfirmation.Delete -> callbacks.onDelete(session)
                    }
                },
                modifier = Modifier.testTag(SessionsTags.CONFIRM),
            ) { Text(stringResource(action), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.sessions_cancel)) } },
    )
}

/**
 * Renames a session. The text stays in the field until the server has taken it; a refusal is read beside the field,
 * with the text still there.
 */
@Composable
fun SessionRenameDialog(
    session: Session,
    callbacks: SessionActionCallbacks,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable(session.id) { mutableStateOf(SessionRows.ownTitle(session).orEmpty()) }
    var followsServer by rememberSaveable(session.id) { mutableStateOf(!session.titleLocked) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(stringResource(R.string.sessions_rename_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.sessions_rename_hint)) },
                    enabled = !followsServer,
                    singleLine = true,
                    isError = error != null,
                    supportingText = error?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth().testTag(SessionsTags.RENAME_FIELD),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Switch(
                        checked = followsServer,
                        onCheckedChange = { followsServer = it },
                        modifier = Modifier.testTag(SessionsTags.RENAME_FOLLOW),
                    )
                    Text(stringResource(R.string.sessions_rename_follow), style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && (followsServer || text.isNotBlank()),
                onClick = {
                    saving = true
                    scope.launch {
                        val failure = callbacks.onRename(session, text, followsServer)
                        saving = false
                        error = failure
                        if (failure == null) onDismiss()
                    }
                },
                modifier = Modifier.testTag(SessionsTags.RENAME_SAVE),
            ) { Text(stringResource(R.string.sessions_rename_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.sessions_cancel)) }
        },
    )
}
