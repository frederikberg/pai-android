package com.frederikberg.pai.transcript

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.transcript.BlockerBanner
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.SessionModelSwitch
import com.frederikberg.pai.kit.transcript.StateWords
import com.frederikberg.pai.kit.transcript.ToolText
import com.frederikberg.pai.ui.theme.PaiColors

object SessionBannerTags {
    const val HEADER = "session-header"
    const val NO_MEMORY = "session-no-memory"
    const val MODEL = "session-model"
    const val BLOCKER = "session-blocker"
    const val DELIVERY = "session-delivery-failure"
    const val MOVED = "session-moved"
    const val BLOCKER_TERMINAL = "session-blocker-open-terminal"
    const val DELIVERY_TERMINAL = "session-delivery-open-terminal"

    fun option(key: String) = "session-blocker-option-$key"
}

/**
 * One line above the transcript: the state's dot and words, the no-memory pill, the model, the
 * tokens, what the session has running, the plan usage and the working folder. It never wraps; it
 * scrolls sideways when the phone is too narrow for all of it.
 */
@Composable
fun SessionHeaderStrip(
    header: SessionHeader,
    dot: @Composable () -> Unit,
    usage: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the model picker; null when the session has no model to switch. */
    onModel: (() -> Unit)? = null,
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag(SessionBannerTags.HEADER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        dot()
        StateWords
            .of(
                header.displayState,
            )?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = muted) }
        if (header.noMemory) {
            Text(
                stringResource(R.string.transcript_no_memory),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier =
                    Modifier
                        .background(MaterialTheme.colorScheme.tertiaryContainer, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag(SessionBannerTags.NO_MEMORY),
            )
        }
        Spacer(Modifier.width(4.dp))
        if (onModel != null) {
            val label = header.modelLabel ?: SessionModelSwitch.DEFAULT_LABEL
            val description = stringResource(R.string.transcript_model_chip, label)
            AssistChip(
                onClick = onModel,
                label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                trailingIcon = {
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                modifier = Modifier.semantics { contentDescription = description }.testTag(SessionBannerTags.MODEL),
            )
        } else {
            header.modelLabel?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = muted,
                    modifier = Modifier.testTag(SessionBannerTags.MODEL),
                )
            }
        }
        Text(
            stringResource(R.string.transcript_tokens, formatTokens(header.tokens)),
            style = MaterialTheme.typography.labelMedium,
            color = muted,
        )
        if (header.agents >
            0
        ) {
            Text(
                pluralStringResource(R.plurals.transcript_agents, header.agents, header.agents),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
            )
        }
        if (header.tasks >
            0
        ) {
            Text(
                pluralStringResource(R.plurals.transcript_tasks, header.tasks, header.tasks),
                style = MaterialTheme.typography.labelMedium,
                color = muted,
            )
        }
        usage()
        // The home folder alone says nothing: a session there is the default.
        header.workingDir?.let(ToolText::abbreviatingHome)?.takeIf { it != "~" }?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = muted, maxLines = 1)
        }
    }
}

/** `18.4k`, `1.2M`: a token count as the header carries it. */
fun formatTokens(tokens: Long): String =
    when {
        tokens >= 1_000_000 -> "%.1fM".format(java.util.Locale.ROOT, tokens / 1_000_000.0)
        tokens >= 1_000 -> "%.1fk".format(java.util.Locale.ROOT, tokens / 1_000.0)
        else -> tokens.toString()
    }

/**
 * What a session waiting on its person says, with the buttons that answer it. Every button is off
 * while one answer is on its way: an answer types into the session, and a second one would land on
 * whatever comes next.
 */
@Composable
fun BlockerBannerView(
    banner: BlockerBanner,
    answeringKey: String?,
    restarting: Boolean,
    onAnswer: (String) -> Unit,
    onRestart: () -> Unit,
    onOpenTerminal: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val busy = answeringKey != null || restarting
    val (text, tone) =
        when (banner) {
            BlockerBanner.SignInWait -> stringResource(R.string.transcript_blocker_sign_in) to PaiColors.roles.warn
            is BlockerBanner.AutoConfirmed -> banner.text to MaterialTheme.colorScheme.onSurfaceVariant
            is BlockerBanner.Unreachable ->
                stringResource(R.string.transcript_blocker_unreachable) to
                    PaiColors.roles.error
            is BlockerBanner.Question ->
                banner.text to
                    if (banner.error) PaiColors.roles.error else PaiColors.roles.warn
            is BlockerBanner.TerminalOnly -> banner.message to PaiColors.roles.error
        }
    Column(
        modifier
            .fillMaxWidth()
            .background(tone.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(SessionBannerTags.BLOCKER),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        when (banner) {
            is BlockerBanner.Question ->
                if (banner.options.isEmpty()) {
                    Text(
                        stringResource(R.string.transcript_blocker_terminal),
                        style = MaterialTheme.typography.labelSmall,
                    )
                    OpenTerminalButton(onOpenTerminal, SessionBannerTags.BLOCKER_TERMINAL)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        banner.options.forEach { option ->
                            OutlinedButton(
                                onClick = { onAnswer(option.key) },
                                enabled = !busy,
                                modifier = Modifier.testTag(SessionBannerTags.option(option.key)),
                            ) {
                                Text(
                                    if (answeringKey ==
                                        option.key
                                    ) {
                                        stringResource(R.string.transcript_blocker_sending)
                                    } else {
                                        option.label
                                    },
                                )
                            }
                        }
                    }
                }
            is BlockerBanner.Unreachable -> {
                if (banner.paneText.isNotBlank()) {
                    Text(
                        banner.paneText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(onClick = onRestart, enabled = !busy) {
                    Text(
                        stringResource(
                            if (restarting) {
                                R.string.transcript_blocker_restarting
                            } else {
                                R.string.transcript_blocker_restart
                            },
                        ),
                    )
                }
            }
            is BlockerBanner.TerminalOnly -> OpenTerminalButton(onOpenTerminal, SessionBannerTags.BLOCKER_TERMINAL)
            else -> Unit
        }
    }
}

/** The way into the terminal from a banner that says only the terminal can help; absent when the session has none. */
@Composable
private fun OpenTerminalButton(
    onOpenTerminal: (() -> Unit)?,
    tag: String,
) {
    if (onOpenTerminal == null) return
    OutlinedButton(onClick = onOpenTerminal, modifier = Modifier.testTag(tag)) {
        Text(stringResource(R.string.transcript_open_terminal))
    }
}

/** A send that failed for good says so, in the server's own words; a pending bubble alone would read as working. */
@Composable
fun DeliveryFailureBanner(
    reason: String,
    onOpenTerminal: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(PaiColors.roles.error.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(SessionBannerTags.DELIVERY),
    ) {
        Text(
            stringResource(R.string.transcript_not_delivered),
            style = MaterialTheme.typography.titleSmall,
            color = PaiColors.roles.error,
        )
        Text(reason, style = MaterialTheme.typography.bodySmall)
        OpenTerminalButton(onOpenTerminal, SessionBannerTags.DELIVERY_TERMINAL)
    }
}

/** The line above a conversation that moved to another machine, with the way to its new copy. */
@Composable
fun MovedMarker(
    text: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .testTag(SessionBannerTags.MOVED),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpen) { Text(stringResource(R.string.transcript_moved_open)) }
    }
}
