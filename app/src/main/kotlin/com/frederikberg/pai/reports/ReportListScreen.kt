package com.frederikberg.pai.reports

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.reports.ReportListQuery
import com.frederikberg.pai.kit.reports.ReportListState
import com.frederikberg.pai.kit.reports.ReportListView
import com.frederikberg.pai.kit.reports.ReportRow
import com.frederikberg.pai.kit.reports.reportTypeName
import com.frederikberg.pai.kit.sessions.SessionTime
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.paddingAboveKeyboard
import com.frederikberg.pai.ui.theme.PaiColors
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

object ReportsTags {
    const val SCREEN = "reports-screen"
    const val LIST = "reports-list"
    const val SEARCH = "reports-search"
    const val FILTER = "reports-filter"
    const val FILTER_SHEET = "reports-filter-sheet"
    const val MARK_ALL = "reports-mark-all"
    const val LIST_MENU = "reports-list-menu"
    const val OLDER = "reports-older"
    const val EMPTY = "reports-empty"
    const val ERROR = "reports-error"
    const val DELETE_CONFIRM = "reports-delete-confirm"
    const val TRANSFER = "reports-transfer-sheet"

    fun row(id: String) = "reports-row-$id"

    fun rowActions(id: String) = "reports-row-actions-$id"

    fun view(view: ReportListView) = "reports-view-${view.wire}"

    fun type(type: String) = "reports-type-$type"

    fun transferTo(id: String) = "reports-transfer-to-$id"

    const val OPEN_ITEMS = "reports-open-items"
    const val ACTION_READ = "reports-action-read"
    const val ACTION_ARCHIVE = "reports-action-archive"
    const val ACTION_TRANSFER = "reports-action-transfer"
    const val ACTION_DELETE = "reports-action-delete"
}

/** What a row or the list asks for; the route wires each to the store. */
class ReportListCallbacks(
    val onBack: () -> Unit,
    val onOpen: (String) -> Unit,
    val onQuery: (ReportListQuery) -> Unit,
    val onRefresh: () -> Unit,
    val onLoadMore: () -> Unit,
    val onMarkAllRead: () -> Unit,
    val onToggleRead: (ReportRow) -> Unit,
    val onToggleArchived: (ReportRow) -> Unit,
    val onTransfer: (ReportRow) -> Unit,
    val onDelete: (ReportRow) -> Unit,
    val onOpenItems: () -> Unit = {},
)

/**
 * The Reports list: the view (Inbox, Unread, Archive), the type filter and search above the rows,
 * newest first. The rows sit in one scroller of their own so the place the reader left them is a place
 * among rows alone. [listState] belongs to the list shown now: the route builds a new one for another
 * list, so a filter never lands the reader partway down rows they have not scrolled.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportListScreen(
    state: ReportListState,
    listState: LazyListState,
    callbacks: ReportListCallbacks,
    onFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unread = state.facets?.unread ?: 0
    var menuOpen by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier.testTag(ReportsTags.SCREEN),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_reports)) },
                navigationIcon = {
                    IconButton(onClick = callbacks.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    AppHeaderActions(
                        after = {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag(ReportsTags.LIST_MENU),
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.reports_more_actions),
                                )
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.reports_mark_all_read)) },
                                    onClick = {
                                        menuOpen = false
                                        callbacks.onMarkAllRead()
                                    },
                                    modifier = Modifier.testTag(ReportsTags.MARK_ALL),
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.app_open_items)) },
                                    onClick = {
                                        menuOpen = false
                                        callbacks.onOpenItems()
                                    },
                                    modifier = Modifier.testTag(ReportsTags.OPEN_ITEMS),
                                )
                            }
                        },
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().paddingAboveKeyboard(padding)) {
            Controls(state.query, unread, callbacks.onQuery, onFilter)
            PullToRefreshBox(
                isRefreshing = state.loading && state.loaded,
                onRefresh = callbacks.onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.reports.isNotEmpty() -> Rows(state, listState, callbacks)
                    !state.loaded && state.loadError == null -> Message(stringResource(R.string.reports_loading))
                    state.loadError != null && !state.loaded ->
                        LoadError(
                            state.loadError.orEmpty(),
                            callbacks.onRefresh,
                        )
                    else -> Message(emptyText(state.query), ReportsTags.EMPTY)
                }
            }
        }
    }
}

@Composable
private fun Controls(
    query: ReportListQuery,
    unread: Int,
    onQuery: (ReportListQuery) -> Unit,
    onFilter: () -> Unit,
) {
    var text by rememberSaveable(query.text) { mutableStateOf(query.text) }
    val submit = { onQuery(query.copy(text = text.trim())) }
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                if (it.isEmpty() && query.text.isNotEmpty()) onQuery(query.copy(text = ""))
            },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.reports_search)) },
            trailingIcon = {
                if (text.isNotEmpty()) {
                    IconButton(onClick = { text = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.reports_search_clear))
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { submit() }),
            modifier = Modifier.fillMaxWidth().testTag(ReportsTags.SEARCH),
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ReportListView.entries.forEachIndexed { index, view ->
                SegmentedButton(
                    selected = query.view == view,
                    onClick = { onQuery(query.copy(view = view)) },
                    shape = SegmentedButtonDefaults.itemShape(index, ReportListView.entries.size),
                    modifier = Modifier.testTag(ReportsTags.view(view)),
                ) { Text(viewTitle(view, unread), maxLines = 1) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onFilter, modifier = Modifier.testTag(ReportsTags.FILTER)) {
                Text(
                    if (query.types.isEmpty()) {
                        stringResource(R.string.reports_filter)
                    } else {
                        stringResource(R.string.reports_filter_count, query.types.size)
                    },
                )
            }
            if (query.types.isNotEmpty()) {
                Text(
                    stringResource(
                        R.string.reports_showing,
                        query.types.joinToString(", ", transform = ::reportTypeName),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onQuery(query.copy(types = emptyList())) }) {
                    Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.reports_filter_clear))
                }
            }
        }
    }
}

/** The Unread view carries the count of unread reports among those not archived. */
@Composable
private fun viewTitle(
    view: ReportListView,
    unread: Int,
): String =
    when (view) {
        ReportListView.Inbox -> stringResource(R.string.reports_view_inbox)
        ReportListView.Unread ->
            if (unread > 0) {
                stringResource(R.string.reports_view_unread_count, unread)
            } else {
                stringResource(R.string.reports_view_unread)
            }
        ReportListView.Archive -> stringResource(R.string.reports_view_archive)
    }

@Composable
private fun emptyText(query: ReportListQuery): String =
    stringResource(
        when {
            query.types.isNotEmpty() || query.text.isNotBlank() -> R.string.reports_empty_filtered
            query.view == ReportListView.Inbox -> R.string.reports_empty_inbox
            query.view == ReportListView.Unread -> R.string.reports_empty_unread
            else -> R.string.reports_empty_archive
        },
    )

@Composable
private fun Message(
    text: String,
    tag: String? = null,
) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
        )
    }
}

@Composable
private fun LoadError(
    text: String,
    onRetry: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text, color = PaiColors.roles.error, modifier = Modifier.testTag(ReportsTags.ERROR))
        Button(onClick = onRetry) { Text(stringResource(R.string.reports_retry)) }
    }
}

@Composable
private fun Rows(
    state: ReportListState,
    listState: LazyListState,
    callbacks: ReportListCallbacks,
) {
    val now = remember(state.reports) { Instant.now() }
    LazyColumn(Modifier.fillMaxSize().testTag(ReportsTags.LIST), state = listState) {
        items(state.rows, key = { it.id }) { row ->
            ReportRowItem(row, now, callbacks)
            HorizontalDivider()
        }
        if (state.hasMore) {
            item(key = "~more") {
                TextButton(
                    onClick = callbacks.onLoadMore,
                    modifier = Modifier.fillMaxWidth().testTag(ReportsTags.OLDER),
                ) { Text(stringResource(R.string.reports_older)) }
            }
        }
        state.error?.let { problem ->
            item(key = "~error") {
                Text(
                    problem,
                    color = PaiColors.roles.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp).testTag(ReportsTags.ERROR),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReportRowItem(
    row: ReportRow,
    now: Instant,
    callbacks: ReportListCallbacks,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = { callbacks.onOpen(row.id) }, onLongClick = { menuOpen = true })
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                .testTag(ReportsTags.row(row.id)),
            verticalAlignment = Alignment.Top,
        ) {
            val dot = stringResource(R.string.reports_unread_dot)
            Box(
                Modifier
                    .padding(top = 7.dp, end = 8.dp)
                    .size(8.dp)
                    .background(if (row.unread) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                    .semantics { if (row.unread) contentDescription = dot },
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            row.chip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    row.source?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Text(
                    row.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (row.unread) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                row.lead?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    factsLine(row, now),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag(ReportsTags.rowActions(row.id))) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.reports_row_actions, row.title),
                )
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            RowMenuItem(
                if (row.unread) R.string.reports_mark_read else R.string.reports_mark_unread,
                ReportsTags.ACTION_READ,
            ) {
                menuOpen = false
                callbacks.onToggleRead(row)
            }
            RowMenuItem(
                if (row.archived) R.string.reports_unarchive else R.string.reports_archive,
                ReportsTags.ACTION_ARCHIVE,
            ) {
                menuOpen = false
                callbacks.onToggleArchived(row)
            }
            RowMenuItem(R.string.reports_transfer, ReportsTags.ACTION_TRANSFER) {
                menuOpen = false
                callbacks.onTransfer(row)
            }
            RowMenuItem(R.string.reports_delete, ReportsTags.ACTION_DELETE) {
                menuOpen = false
                callbacks.onDelete(row)
            }
        }
    }
}

@Composable
private fun RowMenuItem(
    label: Int,
    tag: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick, modifier = Modifier.testTag(tag))
}

/** "Fri 09:00 · 4 min · 2 decisions": when it was filed, then what reading it takes and what waits in it. */
private fun factsLine(
    row: ReportRow,
    now: Instant,
): String {
    val day = SessionTime.label(row.createdAt, now, ZoneId.systemDefault(), Locale.getDefault())
    return if (day == null) row.facts else "$day · ${row.facts}"
}
