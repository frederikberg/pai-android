package com.frederikberg.pai.transcript

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentHandoff
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.composer.ComposerSlot
import com.frederikberg.pai.composer.ComposerTarget
import com.frederikberg.pai.composer.pendingSends
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.api.ForkAction
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.reports.ReportLink
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.transcript.ApiSessionModelRemote
import com.frederikberg.pai.kit.transcript.FeedbackWords
import com.frederikberg.pai.kit.transcript.FullText
import com.frederikberg.pai.kit.transcript.Jump
import com.frederikberg.pai.kit.transcript.MessageFork
import com.frederikberg.pai.kit.transcript.MovedMarker
import com.frederikberg.pai.kit.transcript.ReadAnchor
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.SessionModelSwitch
import com.frederikberg.pai.kit.transcript.TranscriptPictures
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.openitems.InlineItemSlot
import com.frederikberg.pai.openitems.SessionItemsPin
import com.frederikberg.pai.playback.ListenChip
import com.frederikberg.pai.playback.PlaybackBar
import com.frederikberg.pai.sessions.SessionDot
import com.frederikberg.pai.sessions.SessionModelPicker
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.subagents.SubagentBar
import com.frederikberg.pai.usage.UsageBadge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.UUID

/** Wires one open session to its store, the session's row, the composer and the pieces other areas draw. */
@Composable
fun TranscriptRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    route: Route.Session,
) {
    val id = route.id
    val store = remember(id) { graph.transcripts(connection).store(id) }
    val directory = remember { graph.sessionDirectory(connection) }
    val pending = remember { graph.pendingSends(connection) }
    val session by remember(id) { directory.session(id) }.collectAsState()
    val state by store.state.collectAsState()
    val pictureVersions = remember(state.rows) { TranscriptPictures.versions(TranscriptPictures.of(state.rows)) }
    val me by connection.me.me.collectAsState()
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val failedExport = stringResource(R.string.transcript_export_failed)

    // A notification or a link is followed once per visit of this screen; coming back to it from a file restores the reader's place.
    var jumped by rememberSaveable(id) { mutableStateOf(false) }
    DisposableEffect(id) {
        val jump =
            if (jumped) {
                null
            } else {
                route.messageId?.let { Jump.ToMessage(it) } ?: route.notificationId?.let { Jump.ToNotification(it) }
            }
        jumped = true
        store.start(session?.let { ReadAnchor.persisted(it) }, jump)
        onDispose { store.stop() }
    }
    LaunchedEffect(id) { if (session == null) runCatching { directory.refresh(id) } }

    // A reset gives the session another conversation: the transcript is read again from its tail.
    var conversation by remember(id) { mutableStateOf(session?.claudeSessionId) }
    LaunchedEffect(session?.claudeSessionId) {
        val now = session?.claudeSessionId
        if (conversation != null && now != null && now != conversation) store.reloadTail()
        if (now != null) conversation = now
    }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            graph.notices.show(it)
            store.noticeShown()
        }
    }

    var listState by remember(id) { mutableStateOf<LazyListState?>(null) }
    val landing = state.landing
    if (listState == null && landing != null) listState = LazyListState(initialIndex(state, landing))

    var fullText by remember { mutableStateOf<FullText?>(null) }
    var fullTextMessage by remember { mutableStateOf<Long?>(null) }
    var forkTarget by remember { mutableStateOf<Long?>(null) }
    var forkBusy by remember { mutableStateOf<ForkAction?>(null) }
    var forkError by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var feedbackOpen by remember { mutableStateOf(false) }
    var modelOpen by remember { mutableStateOf(false) }
    val feedback = remember(id) { FeedbackDraft(graph.prefs("transcript"), id) }
    var feedbackText by remember(id) { mutableStateOf(feedback.text) }
    var feedbackSending by remember { mutableStateOf(false) }
    var feedbackError by remember { mutableStateOf<String?>(null) }

    val source = remember(id) { AttachmentSource { store.attachment(it) } }
    val openFile: (String, Long?) -> Unit = { path, messageId -> nav.open(Route.FileViewer(id, path, messageId)) }
    val onLink: (String) -> Unit = { link ->
        val report = ReportLink.reportId(link, connection.serverUrl)
        if (link.startsWith("pai-file:")) {
            openFile(link.removePrefix("pai-file:"), null)
        } else if (report != null) {
            nav.open(Route.Report(report))
        } else {
            runCatching { uri.openUri(link) }
        }
    }
    val header = SessionHeader.of(session, state.status, state.sessionTokens)
    val title =
        session?.title?.takeIf { it.isNotBlank() } ?: session?.initialMessage?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.transcript_title)

    TranscriptScreen(
        title = title,
        state = state,
        header = header,
        movedText = session?.let { MovedMarker.text(it) },
        listState = listState,
        list =
            ListCallbacks(
                readerBeganMoving = store::readerBeganMoving,
                readerStoppedMoving = store::readerStoppedMoving,
                appWillScroll = store::appWillScroll,
                scrolled = store::scrolled,
                reportPosition = store::reportPosition,
                landed = store::landed,
                loadOlder = store::loadOlder,
                loadNewer = store::loadNewer,
            ),
        rows =
            RowContext(
                sessionId = id,
                expanded = state.expanded,
                marked = state.marked,
                source = source,
                onToggle = store::toggleExpanded,
                onShowMore = { key ->
                    fullText = store.fullText(key)
                    fullTextMessage = TranscriptRow.messageIdOf(key)
                },
                onOpenFile = openFile,
                pictureVersion = { pictureVersions[it] },
                onLink = onLink,
                onFork =
                    if (MessageFork.isOffered(session)) {
                        { messageId ->
                            forkTarget = messageId
                            forkError = null
                            confirmReset = false
                        }
                    } else {
                        null
                    },
                onPullBack = pending::pullBack,
                item = { marker, messageId -> InlineItemSlot(graph, connection, id, marker, messageId = messageId) },
                listen = { messageId -> ListenChip(graph, connection, id, messageId) },
            ),
        actions =
            TranscriptActions(
                onBack = nav::back,
                onRetry = store::retry,
                onJumpToEnd = store::jumpToEnd,
                onAnswer = store::answerBlocker,
                onRestart = store::restart,
                onOpenMoved = { session?.transferredToSessionId?.let { nav.openSession(it) } },
                onOpenSearch = store::openSearch,
                onCloseSearch = store::closeSearch,
                onSearchText = store::searchText,
                onSearchKind = store::searchKind,
                onSearchOlder = store::searchOlder,
                onSearchNewer = store::searchNewer,
                onFeedback = { feedbackOpen = true },
                onOpenModel = if (SessionModelSwitch.canSwitch(session)) ({ modelOpen = true }) else null,
                onOpenTerminal =
                    session?.takeIf { SessionRows.isDrivable(it) }?.let { { nav.open(Route.Terminal(id)) } },
                onOpenSubagents = if (header.agents > 0) ({ nav.open(Route.Subagents(id)) }) else null,
                onExport = {
                    scope.launch {
                        try {
                            val body = store.export()
                            val file = AttachmentHandoff.write(context, body, "session-$id.json")
                            if (file == null) {
                                graph.notices.show(failedExport)
                            } else {
                                startHandoff(
                                    context,
                                    AttachmentHandoff.intent(context, file, body.contentType, send = true),
                                )
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: ApiError) {
                            graph.notices.show(failedExport + " " + e.userMessage)
                        }
                    }
                },
            ),
        slots =
            TranscriptSlots(
                dot = { SessionDot(header.displayState) },
                usage = { UsageBadge(graph, connection) },
                itemsPin = { SessionItemsPin(graph, connection, id) },
                composer = { modifier ->
                    val subagent = session?.takeIf { it.kind == SessionKind.Subagent }
                    Column(modifier) {
                        PlaybackBar(
                            graph,
                            connection,
                            id,
                            onOpenVoices = { nav.open(Route.SettingsPage(SettingsPage.Voices.id)) },
                        )
                        if (subagent != null) {
                            SubagentBar(
                                graph,
                                connection,
                                subagent,
                                onOpenParent = { nav.openSession(it) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            ComposerSlot(graph, connection, ComposerTarget.Session(id), Modifier.fillMaxWidth())
                        }
                    }
                },
            ),
    )

    fullText?.let { full ->
        FullTextDialog(id, full, source, { pictureVersions[it] }, { openFile(it, fullTextMessage) }, onLink) {
            fullText =
                null
        }
    }
    forkTarget?.let { messageId ->
        ForkDialog(
            running = header.displayState == DisplayState.Working,
            busy = forkBusy,
            error = forkError,
            confirmReset = confirmReset,
            onClone = {
                scope.launch {
                    forkBusy = ForkAction.Clone
                    try {
                        val answer = store.fork(messageId, ForkAction.Clone)
                        forkTarget = null
                        graph.notices.show(MessageFork.doneText(answer, ForkAction.Clone))
                        nav.openSession(answer.session.id)
                    } catch (e: ApiError) {
                        forkError = e.userMessage
                    } finally {
                        forkBusy = null
                    }
                }
            },
            onReset = {
                if (!confirmReset) {
                    confirmReset = true
                } else {
                    scope.launch {
                        forkBusy = ForkAction.Reset
                        try {
                            val answer = store.fork(messageId, ForkAction.Reset)
                            forkTarget = null
                            graph.notices.show(MessageFork.doneText(answer, ForkAction.Reset))
                        } catch (e: ApiError) {
                            forkError = e.userMessage
                        } finally {
                            forkBusy = null
                        }
                    }
                }
            },
            onDismiss = { forkTarget = null },
        )
    }
    if (modelOpen) {
        SessionModelPicker(
            sessionId = id,
            session = session,
            status = state.status,
            remote = remember(connection) { ApiSessionModelRemote(connection.api) },
            onNotice = graph.notices::show,
            onDismiss = { modelOpen = false },
        )
    }
    if (feedbackOpen) {
        FeedbackSheet(
            text = feedbackText,
            isGuest = me?.role == UserRole.Guest,
            sending = feedbackSending,
            error = feedbackError,
            onText = {
                feedbackText = it
                feedback.text = it
            },
            onSend = {
                scope.launch {
                    feedbackSending = true
                    feedbackError = null
                    try {
                        store.sendFeedback(feedbackText, feedback.clientMessageId)
                        feedback.clear()
                        feedbackText = ""
                        feedbackOpen = false
                        graph.notices.show(FeedbackWords.SENT)
                    } catch (e: ApiError) {
                        feedbackError = e.userMessage
                    } finally {
                        feedbackSending = false
                    }
                }
            },
            onDismiss = { feedbackOpen = false },
        )
    }
}

private fun startHandoff(
    context: Context,
    intent: android.content.Intent,
) {
    // No app on the phone takes the file: the chooser says so itself, so there is nothing to add.
    runCatching { context.startActivity(intent) }
}

/**
 * The feedback being written about one session, kept on the phone until the server has it, with the
 * id that makes a resend land on the same report.
 */
private class FeedbackDraft(
    private val prefs: android.content.SharedPreferences,
    sessionId: String,
) {
    private val textKey = "feedback:$sessionId"
    private val idKey = "feedback-id:$sessionId"

    var text: String
        get() = prefs.getString(textKey, "").orEmpty()
        set(value) = prefs.edit { putString(textKey, value) }

    val clientMessageId: String
        get() =
            prefs.getString(idKey, null)
                ?: UUID.randomUUID().toString().also { prefs.edit { putString(idKey, it) } }

    fun clear() = prefs.edit { remove(textKey).remove(idKey) }
}
