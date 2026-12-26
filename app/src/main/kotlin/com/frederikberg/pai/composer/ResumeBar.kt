package com.frederikberg.pai.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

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
    val colors = PaiColors.current
    var confirming by rememberSaveable { mutableStateOf(false) }
    val sentence =
        when (reason) {
            NotDrivable.Moved -> stringResource(R.string.compose_moved)
            NotDrivable.ReadOnly -> stringResource(R.string.compose_read_only)
            NotDrivable.NoMemoryEnded -> stringResource(R.string.compose_no_memory_ended)
            NotDrivable.ResumeMayCollide, NotDrivable.Resume ->
                closeNote ?: stringResource(R.string.compose_not_driven)
        }
    val resumes = reason == NotDrivable.Resume || reason == NotDrivable.ResumeMayCollide
    Column(
        modifier
            .fillMaxWidth()
            .background(colors.bg)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(colors.field)
            .padding(start = 18.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag(ComposerTags.RESUME),
    ) {
        // The words wrap beside the button and, where that would squeeze them, stand above it.
        FlowRow(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (confirming) stringResource(R.string.compose_resume_collide) else sentence,
                style = PaiType.body2,
                color = colors.on2,
                modifier = Modifier.padding(end = 12.dp, top = 6.dp, bottom = 6.dp),
            )
            if (confirming) {
                PaiButton(
                    stringResource(R.string.compose_cancel),
                    { confirming = false },
                    style = PaiButtonStyle.Text,
                )
                PaiButton(stringResource(R.string.compose_resume_anyway), onResume)
            } else if (resumes) {
                PaiButton(
                    stringResource(R.string.compose_resume),
                    { if (reason == NotDrivable.ResumeMayCollide) confirming = true else onResume() },
                )
            }
        }
    }
}
