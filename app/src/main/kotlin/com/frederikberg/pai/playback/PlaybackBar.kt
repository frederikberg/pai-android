package com.frederikberg.pai.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.playback.PlaybackStatus
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.theme.PaiColors

/** What the bar of one session shows. */
data class PlaybackBarState(
    /** Playback is on for the session. */
    val on: Boolean,
    /** The reply in hand when it is this session's. */
    val current: PlaybackCurrent? = null,
    val autoplay: Boolean = false,
)

/** What the bar and the full player do, so a screen takes callbacks and no controller. */
class PlaybackActions(
    val onToggle: () -> Unit = {},
    val onSkip: (deltaMs: Int) -> Unit = {},
    val onSeek: (positionMs: Int) -> Unit = {},
    val onStep: (direction: Int) -> Unit = {},
    val onSpeed: (Double) -> Unit = {},
    val onAutoplay: (Boolean) -> Unit = {},
    val onTurnOff: () -> Unit = {},
    val onOpenSheet: () -> Unit = {},
    val onCloseSheet: () -> Unit = {},
    val onPlayReply: (com.frederikberg.pai.kit.playback.Reply) -> Unit = {},
    val onOpenVoices: () -> Unit = {},
)

/**
 * The mini player docked above a session's composer while playback is on for it, with the full player
 * ([PlaybackSheet]) opening over the transcript from it.
 */
@Composable
fun PlaybackBar(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    onOpenVoices: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val controller = remember(connection) { graph.playback(connection) }
    val state by controller.state.collectAsState()
    val replies by remember(controller, state.current?.sessionId ?: sessionId) {
        controller.repliesIn(state.current?.sessionId ?: sessionId)
    }.collectAsState()
    val shownSession = state.current?.sessionId ?: sessionId
    val actions =
        PlaybackActions(
            onToggle = controller::toggle,
            onSkip = controller::skip,
            onSeek = controller::seekTo,
            onStep = controller::stepReply,
            onSpeed = controller::setSpeed,
            onAutoplay = { controller.setAutoplay(shownSession, it) },
            onTurnOff = { controller.setSessionPlayback(shownSession, false) },
            onOpenSheet = controller::openSheet,
            onCloseSheet = controller::closeSheet,
            onPlayReply = { controller.playReply(shownSession, it) },
            onOpenVoices = {
                controller.closeSheet()
                onOpenVoices()
            },
        )
    val barState =
        PlaybackBarState(
            on = state.isOn(sessionId),
            current = state.current?.takeIf { it.sessionId == sessionId },
            autoplay = state.modes[sessionId]?.autoplay ?: false,
        )
    PlaybackBarContent(barState, actions, modifier)
    if (state.sheetOpen && (state.isOn(sessionId) || state.current != null)) {
        PlaybackSheet(
            PlaybackSheetState(
                sessionTitle = controller.sessionTitle(shownSession),
                modeOn = state.isOn(shownSession),
                autoplay = state.modes[shownSession]?.autoplay ?: false,
                current = state.current,
                speed = state.speed,
                replies = replies,
                heard = state.heard.toSet(),
            ),
            actions,
        )
    }
}

@Composable
fun PlaybackBarContent(
    state: PlaybackBarState,
    actions: PlaybackActions,
    modifier: Modifier = Modifier,
) {
    if (!state.on) return
    val current = state.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.fillMaxWidth().testTag(PlaybackTags.BAR),
    ) {
        Column {
            val progress =
                if (current != null &&
                    current.durationMs > 0
                ) {
                    (current.positionMs.toFloat() / current.durationMs).coerceIn(0f, 1f)
                } else {
                    0f
                }
            Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.outlineVariant)) {
                Box(Modifier.fillMaxWidth(progress).height(2.dp).background(MaterialTheme.colorScheme.primary))
            }
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (current != null) Playing(current, actions) else Idle(state, actions)
                IconButton(onClick = actions.onOpenSheet, modifier = Modifier.testTag(PlaybackTags.BAR_OPEN)) {
                    Icon(PlaybackIcons.Expand, contentDescription = stringResource(R.string.sessiontools_playback_open))
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Playing(
    current: PlaybackCurrent,
    actions: PlaybackActions,
) {
    FilledIconButton(onClick = actions.onToggle, modifier = Modifier.size(44.dp).testTag(PlaybackTags.BAR_TOGGLE)) {
        Icon(
            if (current.isPlayingOrStarting) PlaybackIcons.Pause else Icons.Filled.PlayArrow,
            contentDescription =
                stringResource(
                    if (current.isPlayingOrStarting) {
                        R.string.sessiontools_playback_pause
                    } else {
                        R.string.sessiontools_playback_play
                    },
                ),
        )
    }
    Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
        Text(
            current.title,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val notice = current.notice
        if (notice != null) {
            Text(
                notice,
                style = MaterialTheme.typography.bodySmall,
                color = PaiColors.roles.warn,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Text(
                if (current.status == PlaybackStatus.Loading && current.durationMs == 0) {
                    stringResource(R.string.sessiontools_listen_loading)
                } else {
                    stringResource(
                        R.string.sessiontools_listen_clock,
                        PlaybackModel.formatClock(current.positionMs),
                        PlaybackModel.formatClock(current.durationMs),
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    SkipButton(PlaybackIcons.Replay, R.string.sessiontools_playback_back_10, -PlaybackModel.SKIP_MS, actions.onSkip)
    SkipButton(PlaybackIcons.Forward, R.string.sessiontools_playback_forward_10, PlaybackModel.SKIP_MS, actions.onSkip)
}

/** A skip glyph with the seconds written over it. */
@Composable
internal fun SkipButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: Int,
    deltaMs: Int,
    onSkip: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = { onSkip(deltaMs) }, modifier = modifier) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = stringResource(description), modifier = Modifier.size(28.dp))
            Text(
                (PlaybackModel.SKIP_MS / 1000).toString(),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Idle(
    state: PlaybackBarState,
    actions: PlaybackActions,
) {
    Icon(
        PlaybackIcons.Headphones,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp).size(22.dp),
    )
    Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.sessiontools_playback_idle_title), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.sessiontools_playback_idle_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    AutoplaySwitch(state.autoplay, actions.onAutoplay)
    IconButton(onClick = actions.onTurnOff, modifier = Modifier.testTag(PlaybackTags.BAR_TURN_OFF)) {
        Icon(PlaybackIcons.PowerOff, contentDescription = stringResource(R.string.sessiontools_playback_turn_off_cd))
    }
}

/** Autoplay is a switch of its own per session: it spends characters unattended, so it never follows the person from session to session. */
@Composable
fun AutoplaySwitch(
    on: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.testTag(PlaybackTags.AUTOPLAY), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(
                if (on) R.string.sessiontools_playback_autoplay_on else R.string.sessiontools_playback_autoplay_off,
            ),
            style = MaterialTheme.typography.labelMedium,
        )
        Box(Modifier.width(8.dp))
        Switch(checked = on, onCheckedChange = onChange)
    }
}
