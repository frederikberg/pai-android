package com.frederikberg.pai.playback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.playback.Reply
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiCircleButton
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenu
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

/** What the full player shows. */
data class PlaybackSheetState(
    val sessionTitle: String?,
    val modeOn: Boolean,
    val autoplay: Boolean,
    val current: PlaybackCurrent?,
    val speed: Double,
    /** The session's replies with something to read, oldest first. */
    val replies: List<Reply>,
    val heard: Set<Long>,
)

private const val MAX_LISTED = 30

/** The player over the conversation: the reply being read, where in it, how fast, and the replies to pick from. */
@Composable
fun PlaybackSheet(
    state: PlaybackSheetState,
    actions: PlaybackActions,
) = PaiSheet(
    actions.onCloseSheet,
    Modifier.testTag(PlaybackTags.SHEET),
    title = state.sessionTitle ?: stringResource(R.string.sessiontools_playback_title),
    titleStyle = if (state.sessionTitle != null) PaiType.title.written else PaiType.title,
) {
    PlaybackSheetContent(state, actions)
}

@Composable
fun PlaybackSheetContent(
    state: PlaybackSheetState,
    actions: PlaybackActions,
) {
    val current = state.current
    val colors = PaiColors.current
    val listed = state.replies.takeLast(MAX_LISTED).reversed()
    val at = listed.indexOfFirst { it.messageId == current?.messageId }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            current?.title ?: stringResource(
                if (state.modeOn) R.string.sessiontools_playback_nothing else R.string.sessiontools_playback_off,
            ),
            style = if (current != null) PaiType.body.written else PaiType.body,
            color = if (current != null) colors.on else colors.on2,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        current?.notice?.let {
            Text(it, style = PaiType.body2, color = colors.amber.text, modifier = Modifier.padding(horizontal = 4.dp))
        }
        Scrubber(current, actions.onSeek)
        Transport(current, at, listed.size, actions)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            SpeedChip(state.speed, actions.onSpeed)
            if (state.modeOn) {
                PaiButton(
                    stringResource(R.string.sessiontools_playback_stop_reading),
                    {
                        actions.onTurnOff()
                        actions.onCloseSheet()
                    },
                    Modifier.testTag(PlaybackTags.SHEET_TURN_OFF),
                    style = PaiButtonStyle.Soft,
                )
            }
        }
        PaiGroup {
            if (state.modeOn) {
                PaiSwitchRow(
                    stringResource(R.string.sessiontools_playback_autoplay),
                    state.autoplay,
                    actions.onAutoplay,
                    Modifier.testTag(PlaybackTags.AUTOPLAY),
                )
            }
            PaiRow(
                stringResource(R.string.sessiontools_playback_voices),
                Modifier.testTag(PlaybackTags.SHEET_VOICES),
                opens = RowOpens.Place,
                onClick = actions.onOpenVoices,
            )
        }
        if (listed.isNotEmpty()) Replies(listed, current, state.heard, actions.onPlayReply)
    }
}

/** A drag seeks once, on release: landing in a part nobody has heard yet synthesises it, so a seek per point would spend characters on the way. */
@Composable
private fun Scrubber(
    current: PlaybackCurrent?,
    onSeek: (Int) -> Unit,
) {
    val duration = (current?.durationMs ?: 0).coerceAtLeast(1)
    var drag by remember { mutableStateOf<Float?>(null) }
    val position = drag ?: (current?.positionMs ?: 0).toFloat()
    val label = stringResource(R.string.sessiontools_playback_position)
    Column {
        Slider(
            value = position.coerceIn(0f, duration.toFloat()),
            onValueChange = { drag = it },
            onValueChangeFinished = {
                drag?.let { onSeek(it.toInt()) }
                drag = null
            },
            valueRange = 0f..duration.toFloat(),
            enabled = current != null && current.durationMs > 0,
            modifier = Modifier.semantics { contentDescription = label }.testTag(PlaybackTags.SHEET_SCRUBBER),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(PlaybackModel.formatClock(position.toInt()), style = PaiType.meta, color = PaiColors.current.on3)
            Text(
                PlaybackModel.formatClock(current?.durationMs ?: 0),
                style = PaiType.meta,
                color = PaiColors.current.on3,
            )
        }
    }
}

@Composable
private fun Transport(
    current: PlaybackCurrent?,
    at: Int,
    listedCount: Int,
    actions: PlaybackActions,
) {
    // The list runs newest first, so the earlier reply is further down it.
    val hasEarlier = at >= 0 && at < listedCount - 1
    val hasLater = at > 0
    val playing = current?.isPlayingOrStarting == true
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        PaiIconButton(
            PaiIcons.skipPrevious,
            stringResource(R.string.sessiontools_playback_previous),
            { actions.onStep(-1) },
            Modifier.testTag(PlaybackTags.SHEET_PREVIOUS),
            enabled = hasEarlier,
        )
        PaiIconButton(
            PaiIcons.replay10,
            stringResource(R.string.sessiontools_playback_back_10),
            { actions.onSkip(-PlaybackModel.SKIP_MS) },
            enabled = current != null,
        )
        PaiCircleButton(
            if (playing) PaiIcons.pauseFill else PaiIcons.playArrowFill,
            stringResource(if (playing) R.string.sessiontools_playback_pause else R.string.sessiontools_playback_play),
            actions.onToggle,
            Modifier.testTag(PlaybackTags.SHEET_TOGGLE),
            size = 64.dp,
            enabled = current != null,
        )
        PaiIconButton(
            PaiIcons.forward10,
            stringResource(R.string.sessiontools_playback_forward_10),
            { actions.onSkip(PlaybackModel.SKIP_MS) },
            enabled = current != null,
        )
        PaiIconButton(
            PaiIcons.skipNext,
            stringResource(R.string.sessiontools_playback_next),
            { actions.onStep(1) },
            Modifier.testTag(PlaybackTags.SHEET_NEXT),
            enabled = hasLater,
        )
    }
}

/** The speed in use; a tap offers the others. */
@Composable
private fun SpeedChip(
    speed: Double,
    onSpeed: (Double) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(R.string.sessiontools_playback_speed_cd)
    Box {
        PaiChip(
            PlaybackModel.speedLabel(speed),
            Modifier.semantics { contentDescription = label }.testTag(PlaybackTags.SHEET_SPEED),
            icon = PaiIcons.speed,
            dropdown = true,
            onClick = { open = true },
        )
        PaiMenu(open, { open = false }) {
            PlaybackModel.speeds.forEach { value ->
                Item(PlaybackModel.speedLabel(value), if (value == speed) PaiIcons.check else PaiIcons.speed) {
                    onSpeed(value)
                }
            }
        }
    }
}

/** Every speed as a chip, for the page where it is set for good. */
@Composable
internal fun Speeds(
    speed: Double,
    onSpeed: (Double) -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.sessiontools_playback_speed_cd)
    ChipRow(modifier.semantics { contentDescription = label }.testTag(tag)) {
        PlaybackModel.speeds.forEach { value ->
            PaiChip(PlaybackModel.speedLabel(value), selected = speed == value, onClick = { onSpeed(value) })
        }
    }
}

@Composable
private fun Replies(
    replies: List<Reply>,
    current: PlaybackCurrent?,
    heard: Set<Long>,
    onPlay: (Reply) -> Unit,
) {
    val colors = PaiColors.current
    SectionLabel(stringResource(R.string.sessiontools_playback_replies), inset = 4.dp)
    PaiGroup {
        replies.forEach { reply ->
            val isCurrent = reply.messageId == current?.messageId
            PaiRow(
                title = reply.snippet(REPLY_SNIPPET),
                modifier = Modifier.testTag(PlaybackTags.SHEET_REPLY),
                titleStyle = PaiType.body2.written.copy(color = if (isCurrent) colors.accentText else colors.on),
                leading = {
                    when {
                        isCurrent ->
                            PaiIcon(
                                Sign.ReadRepliesAloud.icon,
                                stringResource(R.string.sessiontools_playback_playing_cd),
                                tint = colors.accentText,
                            )
                        reply.messageId in heard ->
                            PaiIcon(
                                PaiIcons.check,
                                stringResource(R.string.sessiontools_playback_heard_cd),
                                tint = colors.green.text,
                            )
                        else -> PaiIcon(PaiIcons.playArrow, null, tint = colors.on2)
                    }
                },
                onClick = { onPlay(reply) },
            )
        }
    }
}

private const val REPLY_SNIPPET = 120
