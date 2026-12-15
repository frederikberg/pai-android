package com.frederikberg.pai.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.draftLines
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.openitems.hasLiveComposer
import com.frederikberg.pai.kit.reports.ApiReportViewerRemote
import com.frederikberg.pai.kit.reports.ReportListView
import com.frederikberg.pai.kit.reports.ReportPagingDirection
import com.frederikberg.pai.kit.reports.ReportReader
import com.frederikberg.pai.kit.reports.ReportRemoval
import com.frederikberg.pai.kit.reports.ReportRow
import com.frederikberg.pai.kit.reports.ReportViewerStore
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.sessions.sessionList
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * The reader's own state, kept across a rotation by the screen's navigation entry: one viewer store per
 * report, and the path of the list the report was opened from.
 */
internal class ReportReaderModel(
    graph: AppGraph,
    connection: Connection,
    openedId: String,
) : ViewModel() {
    val reader: ReportReader

    init {
        val list = graph.reportList(connection)
        val items = graph.openItems(connection)
        val drafts = graph.draftLines(connection)
        val directory = graph.sessionDirectory(connection)
        val remote = ApiReportViewerRemote(connection.api)
        val positions = graph.reportPositions(connection)
        reader =
            ReportReader(openedId, list.takePath(openedId), graph.appScope) { id ->
                ReportViewerStore(
                    reportId = id,
                    remote = remote,
                    drafts = drafts,
                    scope = graph.appScope,
                    pickSaver = items.pickSaver,
                    positions = positions,
                    viewerIsGuest = !connection.me.capabilities.value.isOwner,
                    sessionLoads = { sessionId ->
                        runCatching { directory.refresh(sessionId) }
                        directory.session(sessionId).value != null
                    },
                )
            }
    }
}

/**
 * One report as its own page: the page in a sandboxed web view, the reports either side of it on the list it
 * was opened from a swipe away, and under it the bar of the session that owns it. Back is the navigation's
 * own: a report opened from a link has nothing to page through.
 */
@Composable
fun ReportRoute(
    graph: AppGraph,
    connection: Connection,
    id: String,
    nav: AppNavigator,
) {
    val model: ReportReaderModel =
        viewModel(factory = viewModelFactory { initializer { ReportReaderModel(graph, connection, id) } })
    val reader = model.reader
    val position by reader.position.collectAsState()
    val current = reader.store(position.currentId)
    val state by current.state.collectAsState()
    val list = remember(graph, connection) { graph.reportList(connection) }
    val sessions by remember(graph, connection) { graph.sessionList(connection).state }.collectAsState()
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val inFront by graph.lifecycle.inFront.collectAsState()

    var shown by remember { mutableStateOf(position.rows) }
    val pager = rememberPagerState(initialPage = shown.indexOf(position.currentId).coerceAtLeast(0)) { shown.size }
    var pendingLink by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var transferring by remember { mutableStateOf(false) }

    // On screen the report counts as opened (a swipe or an archive does that for the one it lands on); away
    // its time on screen is recorded.
    LaunchedEffect(reader, inFront) {
        if (inFront) {
            reader.prepare(reader.position.value.currentId)
            reader.current.appeared()
        } else {
            reader.current.leave()
        }
    }
    // The reports either side of the one on screen are fetched ahead, so a swipe lands on a drawn page.
    LaunchedEffect(reader, position.currentId) {
        reader.prepare(position.currentId)
        reader.prepareNeighbours()
    }
    DisposableEffect(reader) {
        onDispose {
            graph.appScope.launch {
                reader.all.forEach { it.leave() }
                reader.reports.forEach(list::replace)
            }
        }
    }
    // The stream's `reports` signal: an item picked on another device, an owner that changed.
    LaunchedEffect(reader, connection) {
        connection.streams.notifications.events
            .filterIsInstance<NotificationEvent.Signal>()
            .filter { it.name == "reports" }
            .collect { reader.current.refresh() }
    }
    // A swipe that settled on a neighbour moves the reader; a read report left in the Unread view leaves the path.
    LaunchedEffect(pager, reader) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val landed = shown.getOrNull(page) ?: return@collect
            val here = reader.position.value.currentId
            if (landed == here) return@collect
            val direction =
                if (shown.indexOf(landed) <
                    shown.indexOf(here)
                ) {
                    ReportPagingDirection.Newer
                } else {
                    ReportPagingDirection.Older
                }
            if (reader.move(direction)) {
                val rows = reader.position.value.rows
                if (rows != shown) {
                    shown = rows
                    pager.scrollToPage(rows.indexOf(landed).coerceAtLeast(0))
                }
            }
        }
    }

    /** The report on screen left the path: on to its neighbour, or back to the list. */
    fun leave() {
        when (val removal = reader.removeCurrent()) {
            is ReportRemoval.Advance ->
                scope.launch {
                    val target = shown.indexOf(removal.to)
                    if (target >= 0) pager.animateScrollToPage(target)
                    shown = reader.position.value.rows
                    pager.scrollToPage(shown.indexOf(removal.to).coerceAtLeast(0))
                }
            ReportRemoval.Exhausted -> nav.back()
        }
    }

    val archivedWords = stringResource(R.string.reports_archived_notice)
    val unarchivedWords = stringResource(R.string.reports_unarchived_notice)
    val undoWord = stringResource(R.string.reports_undo)

    fun setArchived(archived: Boolean) {
        scope.launch {
            val store = reader.current
            val reportId = store.reportId
            if (!store.setArchived(archived)) return@launch
            val view = reader.position.value.view
            val leavesView = view?.let { if (it == ReportListView.Archive) !archived else archived } ?: archived
            graph.notices.show(if (archived) archivedWords else unarchivedWords, undoWord) {
                graph.appScope.launch {
                    if (!store.setArchived(!archived)) return@launch
                    reader.paging.restore(reportId)
                    shown = reader.position.value.rows
                    list.refresh()
                }
            }
            list.refresh()
            if (leavesView) leave()
        }
    }

    val report = state.report
    ReportViewerScreen(
        header =
            ReportViewerHeader(
                chip = report?.let { ReportRow.of(it).chip },
                title = report?.title,
                unread = report?.unread == true,
                archived = report?.archived == true,
            ),
        notice = state.notice,
        callbacks =
            ReportViewerCallbacks(
                onBack = nav::back,
                onMarkRead = {
                    scope.launch {
                        current.markReadNow()
                        list.refresh()
                    }
                },
                onMarkUnread = { scope.launch { if (current.markUnread()) list.refresh() } },
                onArchive = ::setArchived,
                onDelete = { deleting = true },
                onDismissNotice = current::dismissNotice,
            ),
        page = {
            HorizontalPager(
                state = pager,
                key = { shown[it] },
                userScrollEnabled = position.hasPath,
                beyondViewportPageCount = 1,
                pageSpacing = 20.dp,
                modifier = Modifier.fillMaxSize(),
            ) { index ->
                val store = reader.store(shown[index])
                ReportPage(store, live = abs(index - pager.currentPage) <= 1, onOpenLink = { pendingLink = it })
            }
        },
        bar = {
            val shownReport = state.report
            if (shownReport != null && !state.isForeign) {
                ReportOwnerBar(
                    graph = graph,
                    connection = connection,
                    store = current,
                    report = shownReport,
                    addToMessage = state.addToMessage(canWrite = shownReport.owner.hasLiveComposer),
                    ownerLoads = state.ownerLoads,
                    nav = nav,
                    onTransfer = { transferring = true },
                )
            }
        },
    )

    pendingLink?.let { link ->
        AlertDialog(
            onDismissRequest = { pendingLink = null },
            title = { Text(stringResource(R.string.reports_link_title)) },
            text = { Text(link, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    pendingLink = null
                    runCatching { uri.openUri(link) }
                }) { Text(stringResource(R.string.reports_link_open)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingLink = null }) { Text(stringResource(R.string.reports_cancel)) }
            },
        )
    }
    if (deleting && report != null) {
        ReportDeleteDialog(
            row = ReportRow.of(report),
            onConfirm = {
                deleting = false
                scope.launch {
                    if (current.delete()) {
                        list.remove(current.reportId)
                        leave()
                    }
                }
            },
            onDismiss = { deleting = false },
        )
    }
    if (transferring && report != null) {
        val moved = stringResource(R.string.reports_moved_to)
        val movedNew = stringResource(R.string.reports_moved_new)
        val movedNobody = stringResource(R.string.reports_moved_nobody)
        ReportTransferDialog(
            row = ReportRow.of(report),
            sessions = sessions.rows,
            onMove = { target ->
                transferring = false
                scope.launch {
                    val done = list.transfer(current.reportId, target)
                    current.refresh()
                    val words =
                        when (target) {
                            ReportTransferTarget.NewSession -> movedNew
                            ReportTransferTarget.Nobody -> movedNobody
                            is ReportTransferTarget.Session ->
                                moved.format(
                                    sessions.rows
                                        .firstOrNull { it.id == target.id }
                                        ?.let(SessionRows::title)
                                        .orEmpty(),
                                )
                        }
                    graph.notices.show(
                        if (done) {
                            words
                        } else {
                            list.state.value.error
                                .orEmpty()
                        },
                    )
                }
            },
            onDismiss = { transferring = false },
        )
    }
}

/** One report in the pager: its page once fetched and live, else a line saying what it is waiting for. */
@Composable
private fun ReportPage(
    store: ReportViewerStore,
    live: Boolean,
    onOpenLink: (String) -> Unit,
) {
    val state by store.state.collectAsState()
    val html = state.pageHtml
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            state.error != null -> Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            !live || html == null ->
                Text(
                    stringResource(R.string.reports_loading_report),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            else ->
                ReportWebView(
                    store,
                    html,
                    state.itemsMessage,
                    onOpenLink,
                    Modifier.fillMaxSize().testTag("report-web-${store.reportId}"),
                )
        }
    }
}
