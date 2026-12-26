package com.frederikberg.pai.playback

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.playback.PlaybackStatus
import com.frederikberg.pai.kit.playback.Reply
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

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
    val onPlayReply: (Reply) -> Unit = {},
    val onOpenVoices: () -> Unit = {},
)

/**
 * The line above a session's composer while playback is on for it, with the full player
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
    val colors = PaiColors.current
    val current = state.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(PaiShapes.field)
            .background(colors.field)
            .heightIn(min = 48.dp)
            .testTag(PlaybackTags.BAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (current == null) {
            Box(Modifier.size(48.dp), Alignment.Center) { PaiIcon(Sign.ReadRepliesAloud.icon, null, tint = colors.on2) }
        } else {
            val playing = current.isPlayingOrStarting
            PaiIconButton(
                if (playing) PaiIcons.pauseFill else PaiIcons.playArrowFill,
                stringResource(
                    if (playing) R.string.sessiontools_playback_pause else R.string.sessiontools_playback_play,
                ),
                actions.onToggle,
                Modifier.testTag(PlaybackTags.BAR_TOGGLE),
            )
        }
        Row(
            Modifier
                .weight(1f)
                .clickable(
                    onClickLabel = stringResource(R.string.sessiontools_playback_open),
                    onClick = actions.onOpenSheet,
                ).heightIn(min = 48.dp)
                .testTag(PlaybackTags.BAR_OPEN),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                words(current),
                style = PaiType.body2,
                color = if (current?.notice != null) colors.amber.text else colors.on2,
                modifier = Modifier.weight(1f, fill = false).padding(vertical = 6.dp),
            )
            PaiIcon(PaiIcons.expandLess, null, Modifier.padding(horizontal = 4.dp), tint = colors.on3, size = 20.dp)
        }
        PaiButton(
            stringResource(R.string.sessiontools_playback_stop),
            actions.onTurnOff,
            Modifier.testTag(PlaybackTags.BAR_TURN_OFF),
            style = PaiButtonStyle.Text,
        )
    }
}

@Composable
private fun words(current: PlaybackCurrent?): String =
    when {
        current == null -> stringResource(R.string.sessiontools_playback_reading)
        current.notice != null -> current.notice.orEmpty()
        current.status == PlaybackStatus.Loading && current.durationMs == 0 ->
            stringResource(R.string.sessiontools_listen_loading)
        else ->
            stringResource(
                R.string.sessiontools_playback_reading_at,
                PlaybackModel.formatClock(current.positionMs),
                PlaybackModel.formatClock(current.durationMs),
            )
    }
