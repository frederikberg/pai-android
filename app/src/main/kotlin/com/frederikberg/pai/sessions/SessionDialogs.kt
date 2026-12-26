package com.frederikberg.pai.sessions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.SessionActionRules
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.ui.kit.PaiDialog

/** An action that cannot be taken back, waiting for the person's yes. */
sealed interface SessionConfirmation {
    val session: Session

    data class Close(
        override val session: Session,
    ) : SessionConfirmation

    data class Delete(
        override val session: Session,
    ) : SessionConfirmation
}

@Composable
fun sessionName(session: Session): String = SessionRows.title(session) ?: stringResource(R.string.sessions_untitled)

/** Asks before closing or deleting; a close that deletes (no memory) says so. */
@Composable
fun SessionConfirmDialog(
    confirmation: SessionConfirmation,
    onYes: () -> Unit,
    onDismiss: () -> Unit,
) {
    val session = confirmation.session
    val deletes = SessionActionRules.closeDeletes(session)
    val (title, text, yes) =
        when (confirmation) {
            is SessionConfirmation.Delete ->
                Triple(
                    stringResource(R.string.sessions_delete_title),
                    stringResource(R.string.sessions_delete_text, sessionName(session)),
                    R.string.sessions_delete,
                )
            is SessionConfirmation.Close ->
                if (deletes) {
                    Triple(
                        stringResource(R.string.sessions_close_delete_title),
                        stringResource(R.string.sessions_close_delete_text),
                        R.string.sessions_close_delete,
                    )
                } else {
                    Triple(
                        stringResource(R.string.sessions_close_title),
                        stringResource(R.string.sessions_close_text),
                        R.string.sessions_close,
                    )
                }
        }
    PaiDialog(
        title = title,
        text = text,
        confirm = stringResource(yes),
        dismiss = stringResource(R.string.sessions_keep),
        onConfirm = {
            onDismiss()
            onYes()
        },
        onDismiss = onDismiss,
        confirmModifier = Modifier.testTag(SessionsTags.CONFIRM),
    )
}
