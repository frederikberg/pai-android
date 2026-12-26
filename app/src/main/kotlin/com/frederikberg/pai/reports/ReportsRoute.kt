package com.frederikberg.pai.reports

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.goesAlong
import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.composer.TakenOff
import com.frederikberg.pai.kit.openitems.TransferTarget
import com.frederikberg.pai.kit.openitems.isOpen
import com.frederikberg.pai.kit.reports.ReportListStore
import com.frederikberg.pai.kit.reports.ReportViewport
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.openitems.OpenItemsTab
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.sessions.sessionList
import com.frederikberg.pai.ui.kit.PaiDialog

/**
 * The Reports app wired to the connection; a report opens through [AppNavigator] as [Route.Report]. [openItems]
 * is whether it arrives on the Open items tab.
 */
@Composable
fun ReportsRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    openItems: Boolean,
) {
    val store = remember(graph, connection) { graph.reportList(connection) }
    val sessions by remember(graph, connection) { graph.sessionList(connection).state }.collectAsState()
    val items = remember(graph, connection) { graph.openItems(connection) }
    val itemsState by items.state.collectAsState()
    LaunchedEffect(items) { items.refresh() }
    var onTab by rememberSaveable { mutableStateOf(openItems) }
    var dismissing by rememberSaveable { mutableStateOf(false) }
    val open = itemsState.items.filter { it.isOpen }
    val suggestions = open.filter { it.kind == OpenItemKind.Act }
    ReportListRoute(
        store,
        sessions.rows,
        onBack = nav::back,
        onOpen = { nav.open(Route.Report(it)) },
        openItems =
            OpenItemsTabState(
                open = open.size,
                suggestions = suggestions.size,
                content =
                    if (onTab) {
                        { padding, header -> OpenItemsTab(graph, connection, nav, padding, header) }
                    } else {
                        null
                    },
            ),
        onOpenItems = { onTab = it },
        onDismissSuggestions = { dismissing = true },
        onNotice = { text, undo, action -> graph.notices.show(text, undo, action) },
        onMove = { report, target, name -> graph.moveReport(connection, report, target, name) { store.refresh() } },
        leaveForArchive = { graph.goesAlong(connection).leaveForArchive(it) },
    )
    if (dismissing && suggestions.isNotEmpty()) {
        PaiDialog(
            title = stringResource(R.string.openitems_dismiss_all_title),
            text = stringResource(R.string.openitems_dismiss_all_text),
            confirm = stringResource(R.string.openitems_dismiss_all_confirm, suggestions.size),
            dismiss = stringResource(R.string.reports_cancel),
            onConfirm = {
                dismissing = false
                items.dismissAll(suggestions)
            },
            onDismiss = { dismissing = false },
            confirmModifier = Modifier.testTag(ReportsTags.DISMISS_ALL_CONFIRM),
        )
    }
}

/**
 * The list over its store. The place the reader leaves is kept in the store by row, and the list state
 * built when the screen returns starts at that row and offset, so Back from a report finds the rows
 * exactly where they were; another list (another filter) starts at its top.
 */
@Composable
fun ReportListRoute(
    store: ReportListStore,
    sessions: List<Session>,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    openItems: OpenItemsTabState = OpenItemsTabState(),
    onOpenItems: (Boolean) -> Unit = {},
    onDismissSuggestions: () -> Unit = {},
    onNotice: (text: String, action: String?, onAction: (() -> Unit)?) -> Unit = { _, _, _ -> },
    onMove: (DynamicReport, TransferTarget, sessionName: String?) -> Unit = { _, _, _ -> },
    /** An archived report goes along with no new session's message; answers what Undo puts back. */
    leaveForArchive: suspend (DynamicReport) -> TakenOff? = { null },
) {
    val state by store.state.collectAsState()
    var filtering by rememberSaveable { mutableStateOf(false) }
    var transferring by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    // Again on every return from a report: it may have been read, archived or deleted meanwhile. The rows
    // shown stay until the answer arrives, so nothing moves under the reader.
    LaunchedEffect(store) { store.refresh() }

    val identity = state.query.identity
    val listState =
        remember(store, identity) {
            val place = store.viewportOfCurrentList()
            val index = place?.let { p -> state.reports.indexOfFirst { it.id == p.reportId } } ?: -1
            // The chips are the list's first item.
            LazyListState(if (index >= 0) index + 1 else 0, if (index >= 0) place?.offsetPx ?: 0 else 0)
        }
    LaunchedEffect(listState, identity) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.firstOrNull { (it.key as? String)?.startsWith("~") == false }
        }.collect { first ->
            val id = first?.key as? String
            val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            store.noteViewport(if (id == null || atTop) null else ReportViewport(identity, id, -first.offset))
        }
    }

    val readWords = stringResource(R.string.reports_marked_read)
    val unreadWords = stringResource(R.string.reports_marked_unread)
    val archivedWords = stringResource(R.string.reports_archived_notice)
    val unarchivedWords = stringResource(R.string.reports_unarchived_notice)
    val undoWord = stringResource(R.string.reports_undo)
    val callbacks =
        ReportListCallbacks(
            onBack = onBack,
            onOpen = {
                store.armPath(it)
                onOpen(it)
            },
            onQuery = { next -> store.launch { setQuery(next) } },
            onRefresh = { store.launch { refresh() } },
            onLoadMore = { store.launch { loadMore() } },
            onMarkAllRead = { store.launch { markAllRead() } },
            onToggleRead = { row ->
                store.launch { if (row.unread) markRead(row.id) else markUnread(row.id) }
                onNotice(if (row.unread) readWords else unreadWords, undoWord) {
                    store.launch { if (row.unread) markUnread(row.id) else markRead(row.id) }
                }
            },
            onToggleArchived = { row ->
                store.launch {
                    val report = state.reports.firstOrNull { it.id == row.id }
                    val taken = if (row.archived || report == null) null else leaveForArchive(report)
                    setArchived(row.id, !row.archived)
                    onNotice(if (row.archived) unarchivedWords else archivedWords, undoWord) {
                        store.launch {
                            setArchived(row.id, row.archived)
                            taken?.undo?.invoke()
                        }
                    }
                }
            },
            onTransfer = { transferring = it.id },
            onDelete = { deleting = it.id },
            onOpenItems = onOpenItems,
            onDismissSuggestions = onDismissSuggestions,
        )
    ReportListScreen(state, listState, callbacks, onFilter = { filtering = true }, openItems = openItems)

    if (filtering) {
        ReportFilterSheet(
            facets = state.facets,
            chosen = state.query.types,
            onApply = { types -> store.launch { setQuery(state.query.copy(types = types)) } },
            onDismiss = { filtering = false },
        )
    }
    state.rows.firstOrNull { it.id == transferring }?.let { row ->
        ReportTransferSheet(
            row = row,
            sessions = sessions,
            onMove = { target, name ->
                transferring = null
                state.reports.firstOrNull { it.id == row.id }?.let { onMove(it, target, name) }
            },
            onDismiss = { transferring = null },
        )
    }
    state.rows.firstOrNull { it.id == deleting }?.let { row ->
        ReportDeleteDialog(
            row = row,
            onConfirm = {
                deleting = null
                store.launch { delete(row.id) }
            },
            onDismiss = { deleting = null },
        )
    }
}
