package com.frederikberg.pai.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState

/** Why a session takes no message from here: each says something different, so the composer is replaced, never greyed out. */
enum class NotDrivable {
    /** Its conversation continues in another session. */
    Moved,

    /** A subagent's, a supervisor's or a Computer conversation: read-only by nature. */
    ReadOnly,

    /** A no-memory session is deleted once closed, so there is nothing to resume. */
    NoMemoryEnded,

    /** Closed, and a second process might collide with a terminal still open on it. */
    ResumeMayCollide,

    /** Closed; resuming starts it again here. */
    Resume,
    ;

    companion object {
        private val READ_ONLY_KINDS = setOf(SessionKind.Subagent, SessionKind.Supervisor, SessionKind.Computer)

        fun of(session: Session): NotDrivable? =
            when {
                session.transferredToSessionId != null -> Moved
                session.kind?.let { it in READ_ONLY_KINDS } == true -> ReadOnly
                session.state != SessionState.Closed -> null
                // A crash keeps a grace period in which the ordinary resume still works.
                session.noMemory && !session.closedUnexpectedly -> NoMemoryEnded
                session.discovered && session.remoteControl -> ResumeMayCollide
                else -> Resume
            }
    }
}

/** What the composer becomes while PAI is not driving the session. */
@Composable
fun ResumeBar(
    reason: NotDrivable,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    closeNote: String? = null,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Surface(modifier = modifier.fillMaxWidth().testTag(ComposerTags.RESUME), tonalElevation = 3.dp) {
        Column(Modifier.padding(12.dp)) {
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            val text =
                when (reason) {
                    NotDrivable.Moved -> stringResource(R.string.compose_moved)
                    NotDrivable.ReadOnly -> stringResource(R.string.compose_read_only)
                    NotDrivable.NoMemoryEnded -> stringResource(R.string.compose_no_memory_ended)
                    NotDrivable.ResumeMayCollide, NotDrivable.Resume ->
                        closeNote ?: stringResource(R.string.compose_not_driven)
                }
            Text(text, color = muted, style = MaterialTheme.typography.bodyMedium)
            when {
                reason == NotDrivable.ResumeMayCollide && confirming -> {
                    Text(
                        stringResource(R.string.compose_resume_collide),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.compose_cancel)) }
                    OutlinedButton(onClick = onResume) { Text(stringResource(R.string.compose_resume_anyway)) }
                }
                reason == NotDrivable.ResumeMayCollide ->
                    OutlinedButton(onClick = { confirming = true }, modifier = Modifier.padding(top = 6.dp)) {
                        Text(stringResource(R.string.compose_resume))
                    }
                reason == NotDrivable.Resume ->
                    OutlinedButton(onClick = onResume, modifier = Modifier.padding(top = 6.dp)) {
                        Text(stringResource(R.string.compose_resume))
                    }
                else -> Unit
            }
        }
    }
}
