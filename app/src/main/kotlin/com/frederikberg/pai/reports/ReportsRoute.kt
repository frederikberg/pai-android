package com.frederikberg.pai.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.reports.ReportListStore
import com.frederikberg.pai.kit.reports.ReportViewport
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.sessions.sessionList

/** The Reports list wired to the connection; a report opens through [AppNavigator] as [Route.Report]. */
@Composable
fun ReportsRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    val store = remember(graph, connection) { graph.reportList(connection) }
    val sessions by remember(graph, connection) { graph.sessionList(connection).state }.collectAsState()
    ReportListRoute(store, sessions.rows, onBack = nav::back, onOpen = { nav.open(Route.Report(it)) })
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
) {
    val state by store.state.collectAsState()
    var filtering by remember { mutableStateOf(false) }
    var transferring by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    // Again on every return from a report: it may have been read, archived or deleted meanwhile. The rows
    // shown stay until the answer arrives, so nothing moves under the reader.
    LaunchedEffect(store) { store.refresh() }

    val identity = state.query.identity
    val listState =
        remember(store, identity) {
            val place = store.viewportOfCurrentList()
            val index = place?.let { p -> state.reports.indexOfFirst { it.id == p.reportId } } ?: -1
            LazyListState(maxOf(index, 0), if (index >= 0) place?.offsetPx ?: 0 else 0)
        }
    LaunchedEffect(listState, identity) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.firstOrNull() }.collect { first ->
            val id = first?.key as? String
            val atTop = first == null || (first.index == 0 && first.offset == 0)
            store.noteViewport(
                if (id == null ||
                    id.startsWith("~") ||
                    atTop
                ) {
                    null
                } else {
                    ReportViewport(identity, id, -first.offset)
                },
            )
        }
    }

    val callbacks =
        ReportListCallbacks(
            onBack = onBack,
            onOpen = onOpen,
            onQuery = { next -> store.launch { setQuery(next) } },
            onRefresh = { store.launch { refresh() } },
            onLoadMore = { store.launch { loadMore() } },
            onMarkAllRead = { store.launch { markAllRead() } },
            onToggleRead = { row -> store.launch { if (row.unread) markRead(row.id) else markUnread(row.id) } },
            onToggleArchived = { row -> store.launch { setArchived(row.id, !row.archived) } },
            onTransfer = { transferring = it.id },
            onDelete = { deleting = it.id },
        )
    ReportListScreen(state, listState, callbacks, onFilter = { filtering = true })

    if (filtering) {
        ReportFilterDialog(
            facets = state.facets,
            chosen = state.query.types,
            onApply = { types ->
                filtering = false
                store.launch { setQuery(state.query.copy(types = types)) }
            },
        )
    }
    state.rows.firstOrNull { it.id == transferring }?.let { row ->
        ReportTransferDialog(
            row = row,
            sessions = sessions,
            onMove = { target ->
                transferring = null
                store.launch { transfer(row.id, target) }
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

/**
 * One report. The viewer that draws its page fills this in; until then it names the report the list
 * opened and goes back to the list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportRoute(
    graph: AppGraph,
    connection: Connection,
    id: String,
    nav: AppNavigator,
) {
    val store = remember(graph, connection) { graph.reportList(connection) }
    val state by store.state.collectAsState()
    val title = state.reports.firstOrNull { it.id == id }?.title ?: stringResource(R.string.reports_report_title)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = nav::back) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text(stringResource(R.string.reports_viewer_soon))
        }
    }
}
