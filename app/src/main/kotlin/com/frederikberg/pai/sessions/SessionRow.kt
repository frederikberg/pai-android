package com.frederikberg.pai.sessions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.Dot
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.kit.sessions.SessionTime
import com.frederikberg.pai.ui.theme.PaiColors
import java.time.Instant
import java.time.ZoneId

/** The words for a session's dot; the same text the screen reader says. */
@Composable
fun dotLabel(dot: Dot): String =
    stringResource(
        when (dot) {
            Dot.Starting -> R.string.sessions_state_starting
            Dot.Working -> R.string.sessions_state_working
            Dot.Done -> R.string.sessions_state_done
            Dot.Blocked -> R.string.sessions_state_blocked
            Dot.Error -> R.string.sessions_state_error
            Dot.Closed -> R.string.sessions_state_closed
        },
    )

/**
 * One session: its dot, its name (behind its project), a pin when pinned, when it last did anything,
 * and what it has running. A session that waits on the person, or needs attention, says so in words
 * beside its colour, since those are the two the person must act on.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SessionRow(
    session: Session,
    now: Instant,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dot = SessionRows.dot(session)
    val state = dotLabel(dot)
    val locale = LocalConfiguration.current.locales[0]
    val time =
        remember(session.lastActivityAt, session.createdAt, now, locale) {
            SessionTime.label(SessionRows.activityAt(session), now, ZoneId.systemDefault(), locale)
        }
    val agents = session.activityCounts?.agents ?: 0
    val tasks = session.activityCounts?.tasks ?: 0
    val tokens = SessionRows.tokens(session.sessionTokens)
    val pinned = session.pinnedAt != null
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) { stateDescription = state }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SessionDot(session.displayState)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    SessionRows.title(session) ?: stringResource(R.string.sessions_untitled),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (pinned) {
                    PinIcon(
                        stringResource(R.string.sessions_pinned),
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.size(14.dp),
                    )
                }
            }
            val details =
                listOfNotNull(
                    time,
                    if (agents > 0) pluralStringResource(R.plurals.sessions_agents, agents, agents) else null,
                    if (tasks > 0) pluralStringResource(R.plurals.sessions_tasks, tasks, tasks) else null,
                    tokens?.let { stringResource(R.string.sessions_tokens, it) },
                )
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when (dot) {
            Dot.Blocked -> Text(state, style = MaterialTheme.typography.labelMedium, color = PaiColors.roles.warn)
            Dot.Error -> Text(state, style = MaterialTheme.typography.labelMedium, color = PaiColors.roles.error)
            else -> Unit
        }
    }
}
