package com.frederikberg.pai.playback

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import com.frederikberg.pai.ui.theme.PaiColors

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

/**
 * The full player over the transcript: scrubber, reply-to-reply buttons, autoplay, speed and the
 * session's replies with the ones already heard ticked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaybackSheet(
    state: PlaybackSheetState,
    actions: PlaybackActions,
) {
    ModalBottomSheet(
        onDismissRequest = actions.onCloseSheet,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.testTag(PlaybackTags.SHEET),
    ) {
        PlaybackSheetContent(state, actions)
    }
}

@Composable
fun PlaybackSheetContent(
    state: PlaybackSheetState,
    actions: PlaybackActions,
) {
    val current = state.current
    val listed = state.replies.takeLast(MAX_LISTED).reversed()
    val at = listed.indexOfFirst { it.messageId == current?.messageId }
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.sessiontools_playback_title) + (state.sessionTitle?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (state.modeOn) {
                OutlinedButton(
                    onClick = {
                        actions.onTurnOff()
                        actions.onCloseSheet()
                    },
                    modifier = Modifier.testTag(PlaybackTags.SHEET_TURN_OFF),
                ) { Text(stringResource(R.string.sessiontools_playback_turn_off_long)) }
            }
        }
        Header(state, current)
        Scrubber(current, actions.onSeek)
        Transport(state, current, at, listed.size, actions)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.modeOn) AutoplaySwitch(state.autoplay, actions.onAutoplay)
        }
        Speeds(state.speed, actions.onSpeed, PlaybackTags.SHEET_SPEED)
        TextButton(onClick = actions.onOpenVoices, modifier = Modifier.testTag(PlaybackTags.SHEET_VOICES)) {
            Text(stringResource(R.string.sessiontools_playback_voices))
        }
        if (listed.isNotEmpty()) Replies(listed, current, state.heard, actions.onPlayReply)
    }
}

@Composable
private fun Header(
    state: PlaybackSheetState,
    current: PlaybackCurrent?,
) {
    Column(Modifier.defaultMinSize(minHeight = 56.dp)) {
        if (current != null) {
            Text(
                current.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            current.notice?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = PaiColors.roles.warn) }
        } else {
            Text(
                stringResource(
                    if (state.modeOn) R.string.sessiontools_playback_nothing else R.string.sessiontools_playback_off,
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
            Text(PlaybackModel.formatClock(position.toInt()), style = MaterialTheme.typography.labelSmall)
            Text(PlaybackModel.formatClock(current?.durationMs ?: 0), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Transport(
    state: PlaybackSheetState,
    current: PlaybackCurrent?,
    at: Int,
    listedCount: Int,
    actions: PlaybackActions,
) {
    // The list runs newest first, so the earlier reply is further down it.
    val hasEarlier = at >= 0 && at < listedCount - 1
    val hasLater = at > 0
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = {
            actions.onStep(-1)
        }, enabled = hasEarlier, modifier = Modifier.testTag(PlaybackTags.SHEET_PREVIOUS)) {
            Icon(
                PlaybackIcons.SkipPrevious,
                contentDescription = stringResource(R.string.sessiontools_playback_previous),
            )
        }
        SkipButton(PlaybackIcons.Replay, R.string.sessiontools_playback_back_10, -PlaybackModel.SKIP_MS, actions.onSkip)
        FilledIconButton(
            onClick = actions.onToggle,
            enabled = current != null,
            modifier = Modifier.size(64.dp).testTag(PlaybackTags.SHEET_TOGGLE),
        ) {
            Icon(
                if (current?.isPlayingOrStarting == true) PlaybackIcons.Pause else Icons.Filled.PlayArrow,
                contentDescription =
                    stringResource(
                        if (current?.isPlayingOrStarting ==
                            true
                        ) {
                            R.string.sessiontools_playback_pause
                        } else {
                            R.string.sessiontools_playback_play
                        },
                    ),
                modifier = Modifier.size(32.dp),
            )
        }
        SkipButton(
            PlaybackIcons.Forward,
            R.string.sessiontools_playback_forward_10,
            PlaybackModel.SKIP_MS,
            actions.onSkip,
        )
        IconButton(
            onClick = { actions.onStep(1) },
            enabled = hasLater,
            modifier = Modifier.testTag(PlaybackTags.SHEET_NEXT),
        ) {
            Icon(PlaybackIcons.SkipNext, contentDescription = stringResource(R.string.sessiontools_playback_next))
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Speeds(
    speed: Double,
    onSpeed: (Double) -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.sessiontools_playback_speed_cd)
    FlowRow(
        modifier.semantics { contentDescription = label }.testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PlaybackModel.speeds.forEach { value ->
            FilterChip(
                selected = speed == value,
                onClick = { onSpeed(value) },
                label = { Text(PlaybackModel.speedLabel(value)) },
            )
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
    Column {
        Text(
            stringResource(R.string.sessiontools_playback_replies),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        replies.forEach { reply ->
            val isCurrent = reply.messageId == current?.messageId
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { onPlay(reply) }
                    .testTag(PlaybackTags.SHEET_REPLY),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(28.dp)) {
                    when {
                        isCurrent ->
                            Icon(
                                Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.sessiontools_playback_playing_cd),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        reply.messageId in heard ->
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = stringResource(R.string.sessiontools_playback_heard_cd),
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                    }
                }
                Text(
                    reply.snippet(REPLY_SNIPPET),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val REPLY_SNIPPET = 120
