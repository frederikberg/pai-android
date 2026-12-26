package com.frederikberg.pai.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.ComposerPanel
import com.frederikberg.pai.composer.ComposerTarget
import com.frederikberg.pai.composer.NotDrivable
import com.frederikberg.pai.composer.ResumeBar
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.composer.newSessionStore
import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.kit.composer.CatalogState
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.SessionActionResult
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.reports.ReportOwnerState
import com.frederikberg.pai.kit.reports.ReportViewerStore
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.openitems.AddToMessageButton
import com.frederikberg.pai.sessions.sessionDirectory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object ReportBarTags {
    const val BAR = "report-bar"
    const val OWNER = "report-bar-owner"
    const val RESUME = "report-bar-resume"
    const val TRANSFER = "report-bar-transfer"
    const val NO_SESSION = "report-bar-nobody"
    const val CLOSED_LINE = "report-bar-closed-line"
}

/**
 * The bar under a report: who owns it, Add to message, Transfer, and under it the owner's composer while the
 * owner session runs. One row of fixed height whatever the owner, so nothing jumps when the owner changes:
 * a live session shows its name (opens it), Add to message and Transfer with its composer below; a closed
 * one its name, Resume and Transfer with one muted line instead of a composer; the slot New session (opens
 * the New Session screen), Add to message and Transfer with the New Session composer below; nobody "No
 * session", a greyed Add to message and Assign.
 */
@Composable
fun ReportOwnerBar(
    graph: AppGraph,
    connection: Connection,
    store: ReportViewerStore,
    report: DynamicReport,
    addToMessage: AddToMessage,
    ownerLoads: Boolean,
    nav: AppNavigator,
    onTransfer: () -> Unit,
) {
    val directory = remember(graph, connection) { graph.sessionDirectory(connection) }
    val ownerId = report.owner.sessionId
    val session by remember(ownerId) {
        ownerId?.let { directory.session(it) }
            ?: kotlinx.coroutines.flow.MutableStateFlow(null)
    }.collectAsState()
    val owned = session
    val reason = owned?.let(NotDrivable::of)
    val ownerState = store.ownerState(owned) { NotDrivable.of(it) != null }
    var sent by remember { mutableStateOf(false) }
    var resuming by remember { mutableStateOf(false) }
    var resumeError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val hub = graph.composerHub(connection)
    val resumeFailed = stringResource(R.string.reports_bar_resume_failed)

    // A message went out from the composer under the report: it is read again (a slot's report belongs to the
    // session the send created), and the bar says so for a moment.
    val onSent: () -> Unit = {
        sent = true
        scope.launch {
            store.refresh()
            delay(SENT_MS)
            sent = false
        }
    }
    val resume: () -> Unit = {
        if (ownerId != null) {
            resuming = true
            resumeError = null
            scope.launch {
                val result = hub.resume(ownerId)
                if (result is SessionActionResult.Refused || result is SessionActionResult.Failed) {
                    resumeError = (result as? SessionActionResult.Failed)?.message ?: resumeFailed
                }
                runCatching { directory.refresh(ownerId) }
                store.refresh()
                resuming = false
            }
        }
    }

    ReportOwnerBarContent(
        state = ownerState,
        ownerTitle =
            report.owner.sessionTitle ?: report.owner.taskName ?: stringResource(R.string.reports_bar_session_fallback),
        sent = sent,
        resumable = ownerState == ReportOwnerState.Closed && reason == NotDrivable.Resume,
        resuming = resuming,
        addToMessage = addToMessage,
        onOpenSession = { ownerId?.let { nav.openSession(it) } },
        onNewSession = {
            nav.open(
                com.frederikberg.pai.nav.Route
                    .NewSession(),
            )
        },
        onAddToMessage = store::addToMessage,
        onResume = resume,
        onTransfer = onTransfer,
    ) {
        when (ownerState) {
            ReportOwnerState.Live ->
                if (ownerId != null && ownerLoads) {
                    ComposerPanel(graph, connection, ComposerTarget.Session(ownerId), owned, onQueued = { onSent() })
                }
            ReportOwnerState.Closed ->
                if (reason == NotDrivable.Resume || reason == null) {
                    Text(
                        resumeError ?: stringResource(R.string.reports_bar_closed),
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (resumeError ==
                                null
                            ) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = 12.dp,
                                ).padding(bottom = 8.dp)
                                .testTag(ReportBarTags.CLOSED_LINE),
                    )
                } else {
                    ResumeBar(reason, onResume = resume)
                }
            ReportOwnerState.Slot -> SlotComposer(graph, connection, onSent)
            ReportOwnerState.Nobody -> Unit
        }
    }
}

private const val SENT_MS = 4000L
private val BAR_PADDING = PaddingValues(horizontal = 8.dp)

/** The bar drawn from what it is given. */
@Composable
fun ReportOwnerBarContent(
    state: ReportOwnerState,
    ownerTitle: String,
    sent: Boolean,
    resumable: Boolean,
    resuming: Boolean,
    addToMessage: AddToMessage,
    onOpenSession: () -> Unit,
    onNewSession: () -> Unit,
    onAddToMessage: () -> Unit,
    onResume: () -> Unit,
    onTransfer: () -> Unit,
    below: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().testTag(ReportBarTags.BAR)) {
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(Modifier.weight(1f)) {
                when (state) {
                    ReportOwnerState.Live, ReportOwnerState.Closed ->
                        TextButton(
                            onClick = onOpenSession,
                            contentPadding = BAR_PADDING,
                            modifier = Modifier.testTag(ReportBarTags.OWNER),
                        ) {
                            Text(
                                if (sent) stringResource(R.string.reports_bar_sent) else ownerTitle,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    ReportOwnerState.Slot ->
                        TextButton(
                            onClick = onNewSession,
                            contentPadding = BAR_PADDING,
                            modifier = Modifier.testTag(ReportBarTags.OWNER),
                        ) {
                            Text(
                                stringResource(R.string.reports_bar_new_session),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    ReportOwnerState.Nobody ->
                        Text(
                            stringResource(R.string.reports_bar_no_session),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp).testTag(ReportBarTags.NO_SESSION),
                        )
                }
            }
            if (resumable) {
                Button(onClick = onResume, enabled = !resuming, modifier = Modifier.testTag(ReportBarTags.RESUME)) {
                    Text(stringResource(if (resuming) R.string.reports_bar_resuming else R.string.reports_bar_resume))
                }
            } else {
                AddToMessageButton(addToMessage, onAddToMessage)
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onTransfer,
                    contentPadding = BAR_PADDING,
                    modifier = Modifier.testTag(ReportBarTags.TRANSFER),
                ) {
                    Text(
                        style = MaterialTheme.typography.labelMedium,
                        text =
                            stringResource(
                                if (state ==
                                    ReportOwnerState.Nobody
                                ) {
                                    R.string.reports_bar_assign
                                } else {
                                    R.string.reports_bar_transfer
                                },
                            ),
                        maxLines = 1,
                    )
                }
            }
        }
        below()
    }
}

/** The New Session screen's composer, as the report's own while the slot owns it: same draft, menu and attachments; the pickers stay on that screen. */
@Composable
private fun SlotComposer(
    graph: AppGraph,
    connection: Connection,
    onSent: () -> Unit,
) {
    val hub = graph.composerHub(connection)
    val store = graph.newSessionStore(connection)
    LaunchedEffect(store) { store.load() }
    val catalog by store.state.collectAsState()
    val noMemory by store.noMemory.collectAsState()
    val drafts by hub.drafts.drafts.collectAsState()
    val draft = drafts[NEW_DRAFT_KEY] ?: hub.drafts.get(NEW_DRAFT_KEY)
    val loaded = catalog as? CatalogState.Loaded
    // What is shown is what is sent: a type the screen would preselect is written into the draft.
    LaunchedEffect(loaded, draft.sessionType, draft.workingDir) {
        if (loaded == null || draft.workingDir != null) return@LaunchedEffect
        val wanted = NewSessionRules.typeToSelect(NewSessionRules.offeredTypes(loaded.types), draft.sessionType)
        if (wanted != draft.sessionType) hub.drafts.selectSessionType(wanted)
    }
    var waitingFor by remember { mutableStateOf<String?>(null) }
    val entries by hub.outbox.entries.collectAsState()
    val created = entries.firstOrNull { it.id == waitingFor }?.result?.sessionId
    LaunchedEffect(created) {
        if (created != null) {
            waitingFor = null
            onSent()
        }
    }
    ComposerPanel(
        graph,
        connection,
        ComposerTarget.NewSession,
        session = null,
        sessionType = draft.sessionType,
        newSessionTarget = { it.newSessionTarget(noMemory) },
        onQueued = { waitingFor = it.id },
    )
}
