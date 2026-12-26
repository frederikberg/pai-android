package com.frederikberg.pai.transcript

import android.content.res.Resources
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.composer.ComposerSlot
import com.frederikberg.pai.composer.ComposerTarget
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.composer.modelCatalog
import com.frederikberg.pai.composer.pendingSends
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.ForkResponse
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.api.ForkAction
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.transcript.DeliveryProblem
import com.frederikberg.pai.kit.transcript.Jump
import com.frederikberg.pai.kit.transcript.MessageFork
import com.frederikberg.pai.kit.transcript.ModelLabels
import com.frederikberg.pai.kit.transcript.ReadAnchor
import com.frederikberg.pai.kit.transcript.ServerTime
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.TranscriptPictures
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.openitems.InlineItemSlot
import com.frederikberg.pai.openitems.SessionItemsPin
import com.frederikberg.pai.playback.ListenChip
import com.frederikberg.pai.playback.PlaybackBar
import com.frederikberg.pai.playback.playback
import com.frederikberg.pai.sessions.SessionActions
import com.frederikberg.pai.sessions.SessionSheetHost
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.subagents.SubagentBar
import com.frederikberg.pai.ui.markdown.LocalSearchWords
import com.frederikberg.pai.ui.markdown.rememberCopy
import com.frederikberg.pai.usage.ultrafastMonth
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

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
    val scope = rememberCoroutineScope()

    // A notification or a link is followed once: coming back to the session from a file restores the
    // reader's place. It counts as followed only when the list has landed, for this screen can be built
    // anew before that (the app starting, the phone turned), and would then open somewhere else.
    var jumped by rememberSaveable(id) { mutableStateOf(false) }
    DisposableEffect(id) {
        val jump =
            if (jumped) {
                null
            } else {
                route.messageId?.let { Jump.ToMessage(it) } ?: route.notificationId?.let { Jump.ToNotification(it) }
            }
        store.start(session?.let { ReadAnchor.persisted(it) }, jump)
        if (route.search && !jumped) store.openSearch()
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

    var opened by rememberSaveable(id) { mutableStateOf<String?>(null) }
    var menuOpen by rememberSaveable(id) { mutableStateOf(false) }
    var forkTarget by rememberSaveable(id) { mutableStateOf<Long?>(null) }
    var forkBusy by remember { mutableStateOf<ForkAction?>(null) }
    var forkError by remember { mutableStateOf<String?>(null) }
    var confirmReset by rememberSaveable(id) { mutableStateOf(false) }

    val source = remember(id) { AttachmentSource { store.attachment(it) } }
    val openFile: (String, Long?) -> Unit = { path, messageId -> nav.open(Route.FileViewer(id, path, messageId)) }
    val onLink = rememberLinkOpener(connection, nav) { openFile(it, null) }
    val copyText = rememberCopy()
    val onCopy: (String) -> Unit = { key -> scope.launch { store.fullText(key)?.let { copyText(it.copy) } } }
    val onShowAll: (String) -> Unit = { key -> nav.open(Route.FullText(id, key)) }
    // A model of another engine is named by the server's own badge; the catalogue is read for it when it is needed.
    val catalogStore = remember(connection) { graph.modelCatalog(connection) }
    val catalog by catalogStore.catalog.collectAsState()
    val otherEngine = ModelLabels.isOtherEngine(state.status?.pendingModel ?: session?.pendingModel ?: session?.model)
    LaunchedEffect(otherEngine) { if (otherEngine && catalog == null) catalogStore.refresh() }
    val sessionActions = remember(connection) { SessionActions(graph, connection) }
    val header = SessionHeader.of(session, state.status, state.sessionTokens, catalog)
    val title =
        session?.title?.takeIf { it.isNotBlank() } ?: session?.initialMessage?.takeIf { it.isNotBlank() }
            ?: stringResource(R.string.transcript_title)

    val running = header.displayState == DisplayState.Working || (header.displayState == null && state.processing)
    val turnBegan = remember(state.rows) { state.rows.lastOrNull { it is TranscriptRow.Bubble }?.at }
    val hub = graph.composerHub(connection)
    val sentMessages by hub.sentMessages.messages.collectAsState()
    val sent = sentMessages.firstOrNull { it.sessionId == id }
    val delivery =
        remember(header, sent, state.rows, session?.initialMessage) {
            DeliveryProblem.of(
                header,
                sent,
                session?.initialMessage,
                lastArrivedAt = state.rows.lastOrNull { it is TranscriptRow.Bubble }?.at,
                onItsWay = state.rows.any { it is TranscriptRow.Pending },
            )
        }
    // The message whose words went back into the message box: nothing more to say about it.
    var putBackOf by rememberSaveable(id) { mutableStateOf<Long?>(UNTOUCHED) }
    val me by connection.me.me.collectAsState()
    val visibleItems = remember(id) { mutableStateOf(emptySet<ShownItem>()) }
    VisibleItems(listState, state.rows, visibleItems)
    val items = remember(id) { ConversationItems(visibleItems) { item -> store.showItem(item.messageId, item.marker) } }
    val searched =
        state.search
            .takeIf { it.open }
            ?.query
            .orEmpty()
    val words = remember(searched) { searched.split(WHITESPACE).filter { it.isNotEmpty() } }

    CompositionLocalProvider(LocalConversationItems provides items, LocalSearchWords provides words) {
        TranscriptScreen(
            title = title,
            state = state,
            header = header,
            moved =
                session?.takeIf { it.transferredToSessionId != null }?.let {
                    Moved(
                        ServerTime.instant(it.transferredAt),
                    )
                },
            delivery = delivery.takeIf { it?.text == null || sent?.atMs != putBackOf },
            turnBegan = turnBegan,
            month = session?.let { ultrafastMonth(graph, connection, it, running) },
            listState = listState,
            list =
                ListCallbacks(
                    readerBeganMoving = store::readerBeganMoving,
                    readerStoppedMoving = store::readerStoppedMoving,
                    appWillScroll = store::appWillScroll,
                    scrolled = store::scrolled,
                    reportPosition = store::reportPosition,
                    landed = {
                        jumped = true
                        store.landed()
                    },
                    loadOlder = store::loadOlder,
                    loadNewer = store::loadNewer,
                ),
            rows =
                RowContext(
                    sessionId = id,
                    marked = state.marked,
                    running = running,
                    source = source,
                    onOpen = { opened = it },
                    onShowAll = onShowAll,
                    onOpenTable = { key, index -> nav.open(Route.TableViewer(id, key, index)) },
                    onCopy = onCopy,
                    onOpenFile = openFile,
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
                    onListen = { messageId ->
                        val playback = graph.playback(connection)
                        val reply = playback.repliesIn(id).value.firstOrNull { it.messageId == messageId }
                        if (reply != null) playback.playReply(id, reply)
                    },
                    onPullBack = pending::pullBack,
                    onRetry = pending::retry,
                    item = {
                        marker,
                        messageId,
                        ->
                        InlineItemSlot(graph, connection, id, marker, messageId = messageId)
                    },
                    listen = { messageId -> ListenChip(graph, connection, id, messageId) },
                    pictureVersion = { pictureVersions[it] },
                ),
            actions =
                TranscriptActions(
                    onBack = nav::back,
                    onRetry = store::retry,
                    onJumpToEnd = store::jumpToEnd,
                    onMenu = { menuOpen = true },
                    onCloseSearch = store::closeSearch,
                    onSearchText = store::searchText,
                    onSearchKind = store::searchKind,
                    onSearchOlder = store::searchOlder,
                    onSearchNewer = store::searchNewer,
                    banners =
                        BannerActions(
                            // The live stream says what became of an answer, but may lag: the session is read again at once.
                            onAnswer = { key ->
                                store.answerBlocker(key) { runCatching { directory.refresh(id) } }
                            },
                            onRestart = store::restart,
                            onUnhide = { session?.let(sessionActions::toggleHidden) },
                            onOpenMoved = { session?.transferredToSessionId?.let { nav.openSession(it) } },
                            onOpenTerminal =
                                session
                                    ?.takeIf { SessionRows.isDrivable(it) && me?.role != UserRole.Guest }
                                    ?.let { { nav.open(Route.Terminal(id)) } },
                            onPutBack = { words ->
                                putBackOf = sent?.atMs
                                hub.drafts.appendLines(id, listOf(words))
                            },
                            onReport = { nav.open(Route.ReportProblem(sessionId = id)) },
                        ),
                ),
            slots =
                TranscriptSlots(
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
                                GuestMistralBanner(graph, connection, session)
                                ComposerSlot(graph, connection, ComposerTarget.Session(id), Modifier.fillMaxWidth())
                            }
                        }
                    },
                ),
        )
        val sheet = BodyActions(onCopy, onShowAll, onLink)
        when (val row = opened?.let { key -> state.rows.firstOrNull { it.key == key } }) {
            is TranscriptRow.Activity -> ActivitySheet(row, running, sheet) { opened = null }
            is TranscriptRow.Card ->
                CardSheet(row, sheet, { nav.open(Route.TableViewer(id, row.key, it)) }) { opened = null }
            else -> Unit
        }
    }

    if (menuOpen) {
        SessionSheetHost(graph, connection, id, nav, onFind = store::openSearch, onClose = { menuOpen = false })
    }
    forkTarget?.let { messageId ->
        val resources = LocalResources.current

        fun fork(action: ForkAction) {
            forkBusy = action
            forkError = null
            scope.launch {
                try {
                    val answer = store.fork(messageId, action)
                    forkTarget = null
                    graph.notices.show(forkedWords(resources, answer, action))
                    if (action == ForkAction.Clone) nav.openSession(answer.session.id)
                } catch (e: ApiError) {
                    forkError = e.userMessage
                } finally {
                    forkBusy = null
                }
            }
        }
        ForkSheet(
            running = running,
            busy = forkBusy,
            error = forkError,
            confirmReset = confirmReset,
            onClone = { fork(ForkAction.Clone) },
            onReset = { confirmReset = true },
            onConfirmReset = {
                confirmReset = false
                fork(ForkAction.Reset)
            },
            onKeep = { confirmReset = false },
            onDismiss = { forkTarget = null },
        )
    }
}

/** Before anything was put back; null is a message this phone has no record of sending. */
private const val UNTOUCHED = -1L

private val WHITESPACE = Regex("\\s+")

private fun forkedWords(
    resources: Resources,
    answer: ForkResponse,
    action: ForkAction,
): String {
    val error = answer.launchError
    val removed = resources.getQuantityString(R.plurals.transcript_reset_removed, answer.removed, answer.removed)
    return when (action) {
        ForkAction.Clone ->
            if (error == null) {
                resources.getString(R.string.transcript_cloned)
            } else {
                resources.getString(R.string.transcript_cloned_not_started, error)
            }
        ForkAction.Reset ->
            if (error == null) removed else resources.getString(R.string.transcript_reset_not_started, removed, error)
    }
}

/**
 * Opens what a message links to: this server's sessions, todos and reports in the app, a file of the session in the
 * viewer, everything else outside.
 */
@Composable
internal fun rememberLinkOpener(
    connection: Connection,
    nav: AppNavigator,
    onFile: (String) -> Unit,
): (String) -> Unit {
    val uri = LocalUriHandler.current
    return { link ->
        val inside = connection.serverUrl.toHttpUrlOrNull()?.host
        val target =
            if (link.startsWith("pai:") || (inside != null && link.toHttpUrlOrNull()?.host == inside)) {
                DeepLink.parse(link)
            } else {
                null
            }
        when {
            link.startsWith("pai-file:") -> onFile(link.removePrefix("pai-file:"))
            target != null -> nav.openLink(target)
            else -> runCatching { uri.openUri(link) }
        }
    }
}
