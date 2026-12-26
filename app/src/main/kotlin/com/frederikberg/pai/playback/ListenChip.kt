package com.frederikberg.pai.playback

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.playback.PlaybackStatus
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiIcons
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** What a Listen chip shows: the player's state for its reply when it is the one in hand, and whether it was heard to the end. */
data class ListenChipState(
    val current: PlaybackCurrent? = null,
    val heard: Boolean = false,
)

/** Reads one reply aloud, from beside the reply: Listen, then the position while it plays, then Listen again. */
@Composable
fun ListenChip(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    messageId: Long,
    modifier: Modifier = Modifier,
) {
    val controller = remember(connection) { graph.playback(connection) }
    val replies by remember(controller, sessionId) { controller.repliesIn(sessionId) }.collectAsState()
    val reply = replies.firstOrNull { it.messageId == messageId } ?: return Box(modifier)
    // Only the chip of the reply in hand changes with the position, so the others do not redraw twice a second.
    val view by remember(controller, messageId) {
        controller.state
            .map { ListenChipState(it.current?.takeIf { c -> c.messageId == messageId }, messageId in it.heard) }
            .distinctUntilChanged()
    }.collectAsState(ListenChipState())
    Box(modifier) { ListenChipContent(view, onClick = { controller.playReply(sessionId, reply) }) }
}

@Composable
fun ListenChipContent(
    state: ListenChipState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = state.current
    val label =
        when {
            current == null ->
                stringResource(
                    if (state.heard) R.string.sessiontools_listen_again else R.string.sessiontools_listen,
                )
            current.status == PlaybackStatus.Error -> stringResource(R.string.sessiontools_listen_retry)
            current.durationMs > 0 ->
                stringResource(
                    R.string.sessiontools_listen_clock,
                    PlaybackModel.formatClock(current.positionMs),
                    PlaybackModel.formatClock(current.durationMs),
                )
            else -> stringResource(R.string.sessiontools_listen_loading)
        }
    val description =
        stringResource(
            when {
                current == null -> R.string.sessiontools_listen_cd
                current.isPlayingOrStarting -> R.string.sessiontools_listen_pause_cd
                else -> R.string.sessiontools_listen_resume_cd
            },
        )
    PaiChip(
        label,
        modifier.semantics { contentDescription = description }.testTag(PlaybackTags.CHIP),
        icon = if (current?.isPlayingOrStarting == true) PaiIcons.pauseFill else PaiIcons.playArrowFill,
        selected = current != null,
        onClick = onClick,
    )
}
