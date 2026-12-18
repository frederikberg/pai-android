package com.frederikberg.pai.subagents

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SubagentControls
import com.frederikberg.pai.contract.SubagentNudge
import com.frederikberg.pai.contract.SubagentNudgeKind
import com.frederikberg.pai.contract.SubagentNudgeState
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.subagents.SubagentBarPresenter
import com.frederikberg.pai.kit.subagents.SubagentControlsState
import com.frederikberg.pai.kit.subagents.subagentLabel
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.ui.theme.PaiColors

object SubagentBarTags {
    const val BAR = "subagent-bar"
    const val READ_ONLY = "subagent-read-only"
    const val FIELD = "subagent-message-field"
    const val SEND = "subagent-send"
    const val STOP = "subagent-stop"
    const val END = "subagent-end"
    const val END_CANCEL = "subagent-end-cancel"
    const val OPEN_PARENT = "subagent-open-parent"
    const val NUDGE = "subagent-nudge"
}

/**
 * The bar under a subagent's transcript, in place of the composer. A subagent cannot be written to
 * directly, so a message goes through its conversation and shows how far it got; Stop stops this one
 * agent and nothing else. [onOpenParent] opens the conversation that started it.
 */
@Composable
fun SubagentBar(
    graph: AppGraph,
    connection: Connection,
    session: Session,
    onOpenParent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val store = remember(graph, connection, session.id) { graph.subagentControls(connection, session.id) }
    val state by store.state.collectAsState()
    val directory = remember(graph, connection) { graph.sessionDirectory(connection) }
    val own by directory.session(session.id).collectAsState()
    val parent by directory.session(session.parentSessionId.orEmpty()).collectAsState()
    // Nothing arrives on the agent's own stream when its controls change: its row or its conversation's moving is the cue.
    val cue = listOf(own?.lastActivityAt, parent?.activityCounts?.agents, parent?.state?.raw)
    LaunchedEffect(store, cue) { store.refresh() }
    LaunchedEffect(store, state.hasPending) { store.pollWhilePending() }
    val actionError = state.actionError
    LaunchedEffect(actionError) {
        if (actionError != null) {
            graph.notices.show(actionError)
            store.clearActionError()
        }
    }
    SubagentBarContent(
        state = state,
        label = session.subagentLabel ?: stringResource(R.string.openitems_bar_this_agent),
        parentId = session.parentSessionId,
        onText = store::setText,
        onSend = store::send,
        onStop = store::stop,
        onConfirmEnd = store::setConfirmingEnd,
        onOpenParent = onOpenParent,
        modifier = modifier,
    )
}

@Composable
fun SubagentBarContent(
    state: SubagentControlsState,
    label: String,
    parentId: String?,
    onText: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onConfirmEnd: (Boolean) -> Unit,
    onOpenParent: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val controls = state.controls
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag(SubagentBarTags.BAR),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.listedNudges.forEach { NudgeRow(it) }
        if (controls != null && controls.canNudge) {
            MessageField(state, label, onText, onSend)
            Hints(state, controls)
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth().testTag(SubagentBarTags.READ_ONLY),
            ) {
                Text(
                    controls?.reason ?: stringResource(R.string.openitems_bar_read_only),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
            if (state.endsForGood) EndAgent(state, label, onStop, onConfirmEnd)
        }
        if (controls ==
            null
        ) {
            state.loadError?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = PaiColors.roles.error,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (controls != null && controls.canNudge && controls.canInterrupt) {
                val title =
                    when {
                        state.isStopping -> stringResource(R.string.openitems_bar_stopping)
                        state.typedMessage.isEmpty() -> stringResource(R.string.openitems_bar_stop)
                        else -> stringResource(R.string.openitems_bar_stop_and_send)
                    }
                StopButton(title, enabled = !state.isBusy, onClick = onStop, tag = SubagentBarTags.STOP)
            }
            Spacer(Modifier.weight(1f))
            if (parentId != null) {
                TextButton(
                    onClick = { onOpenParent(parentId) },
                    modifier = Modifier.testTag(SubagentBarTags.OPEN_PARENT),
                ) {
                    Text(stringResource(R.string.openitems_bar_open_parent))
                }
            }
        }
    }
}

@Composable
private fun MessageField(
    state: SubagentControlsState,
    label: String,
    onText: (String) -> Unit,
    onSend: () -> Unit,
) {
    // The field owns its text while it is typed into: a value read back through the store's flow lags the keys
    // and drops some. The store's text is taken in when a send or a stop ends, which may have emptied it.
    var text by remember { mutableStateOf(state.text) }
    LaunchedEffect(state.isBusy) { if (!state.isBusy) text = state.text }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                onText(it)
            },
            placeholder = { Text(stringResource(R.string.openitems_bar_message_field, label)) },
            maxLines = 5,
            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(SubagentBarTags.FIELD),
        )
        IconButton(onClick = onSend, enabled = state.canSend, modifier = Modifier.testTag(SubagentBarTags.SEND)) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.openitems_bar_send))
        }
    }
}

/** One line per button, so each says what pressing it does. */
@Composable
private fun Hints(
    state: SubagentControlsState,
    controls: SubagentControls,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SubagentBarPresenter.sendHint(controls.messageLands)?.let { Hint(it) }
        if (controls.canInterrupt) Hint(SubagentBarPresenter.stopHint(state.typedMessage.isNotEmpty()))
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A foreground agent cannot be continued, so ending it asks first: the first tap arms the button, the second ends the agent. */
@Composable
private fun EndAgent(
    state: SubagentControlsState,
    label: String,
    onStop: () -> Unit,
    onConfirmEnd: (Boolean) -> Unit,
) {
    val confirming = state.isConfirmingEnd
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(SubagentBarPresenter.endHint(confirming, label))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (confirming) {
                TextButton(onClick = {
                    onConfirmEnd(false)
                }, enabled = !state.isBusy, modifier = Modifier.testTag(SubagentBarTags.END_CANCEL)) {
                    Text(stringResource(R.string.openitems_bar_cancel))
                }
            }
            val title =
                when {
                    state.isStopping -> stringResource(R.string.openitems_bar_ending)
                    confirming -> stringResource(R.string.openitems_bar_end_for_good)
                    else -> stringResource(R.string.openitems_bar_end_agent)
                }
            StopButton(title, enabled = !state.isBusy, onClick = {
                if (confirming) onStop() else onConfirmEnd(true)
            }, tag = SubagentBarTags.END)
        }
    }
}

@Composable
private fun StopButton(
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val error = PaiColors.roles.error
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.dp, error.copy(alpha = 0.45f)),
        modifier = Modifier.heightIn(min = 48.dp).testTag(tag),
    ) {
        Text(title, color = error)
    }
}

@Composable
private fun NudgeRow(nudge: SubagentNudge) {
    val failed = nudge.state == SubagentNudgeState.Failed
    val done = SubagentBarPresenter.isDone(nudge)
    val kind =
        if (nudge.kind ==
            SubagentNudgeKind.Interrupt
        ) {
            stringResource(R.string.openitems_bar_stop_kind)
        } else {
            stringResource(R.string.openitems_bar_message_kind)
        }
    Row(
        Modifier.testTag(SubagentBarTags.NUDGE),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            shape = RoundedCornerShape(4.dp),
            color =
                when {
                    failed -> PaiColors.roles.error.copy(alpha = 0.15f)
                    done -> PaiColors.roles.dotDone.copy(alpha = 0.15f)
                    else -> MaterialTheme.colorScheme.surfaceContainer
                },
        ) {
            Text(
                SubagentBarPresenter.stateLabel(nudge.state),
                style = MaterialTheme.typography.labelMedium,
                color = if (failed) PaiColors.roles.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        Text(
            SubagentBarPresenter.detail(nudge),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}
