package com.frederikberg.pai.reports

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.DynamicReportKind
import com.frederikberg.pai.kit.reports.ReportListQuery
import com.frederikberg.pai.kit.reports.ReportListState
import com.frederikberg.pai.kit.reports.ReportListView
import com.frederikberg.pai.kit.reports.ReportRow
import com.frederikberg.pai.kit.reports.reportTypeName
import com.frederikberg.pai.kit.transcript.ServerTime
import com.frederikberg.pai.notifications.SwipeHint
import com.frederikberg.pai.notifications.UnreadIcon
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.SlideBackAfterSwipe
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PressMenu
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType

object ReportsTags {
    const val SCREEN = "reports-screen"
    const val LIST = "reports-list"
    const val SEARCH = "reports-search"
    const val SEARCH_FIELD = "reports-search-field"
    const val FILTER = "reports-filter"
    const val FILTER_SHEET = "reports-filter-sheet"
    const val MARK_ALL = "reports-mark-all"
    const val LIST_MENU = "reports-list-menu"
    const val OLDER = "reports-older"
    const val EMPTY = "reports-empty"
    const val ERROR = "reports-error"
    const val DELETE_CONFIRM = "reports-delete-confirm"
    const val DISMISS_ALL = "reports-dismiss-all"
    const val DISMISS_ALL_CONFIRM = "reports-dismiss-all-confirm"

    fun row(id: String) = "reports-row-$id"

    fun view(view: ReportListView) = "reports-view-${view.wire}"

    fun type(type: String) = "reports-type-$type"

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
    /** The Open items tab chosen or left. */
    val onOpenItems: (Boolean) -> Unit = {},
    val onDismissSuggestions: () -> Unit = {},
)

/** The Open items tab: how many wait, how many suggestions could be dismissed, and, while it is chosen, its list. */
class OpenItemsTabState(
    val open: Int = 0,
    val suggestions: Int = 0,
    val content: (@Composable (padding: PaddingValues, header: @Composable () -> Unit) -> Unit)? = null,
)

/**
 * The Reports app: its tabs as chips (Inbox, Unread, Archive, Open items) under the title, then the chosen
 * list, newest first. The rows sit in one scroller of their own so the place the reader left them is a place
 * among rows alone. [listState] belongs to the list shown now: the route builds a new one for another list,
 * so a filter never lands the reader partway down rows they have not scrolled.
 */
@Composable
fun ReportListScreen(
    state: ReportListState,
    listState: LazyListState,
    callbacks: ReportListCallbacks,
    onFilter: () -> Unit,
    modifier: Modifier = Modifier,
    openItems: OpenItemsTabState = OpenItemsTabState(),
) {
    val onTab = openItems.content != null
    var searching by rememberSaveable { mutableStateOf(state.query.text.isNotEmpty()) }
    val closeSearch = {
        searching = false
        if (state.query.text.isNotEmpty()) callbacks.onQuery(state.query.copy(text = ""))
    }
    BackHandler(enabled = searching && !onTab, onBack = closeSearch)
    PaiScaffold(
        modifier = modifier.testTag(ReportsTags.SCREEN),
        topBar = {
            if (searching && !onTab) {
                SearchBar(state.query, callbacks.onQuery, closeSearch)
            } else {
                Bar(state, openItems, callbacks, onSearch = { searching = true }, onFilter = onFilter)
            }
        },
    ) { padding ->
        val chips: @Composable () -> Unit = { Chips(state, openItems, callbacks) }
        val tab = openItems.content
        if (tab != null) {
            tab(padding, chips)
        } else {
            PaiRefresh(refreshing = state.loading && state.loaded, onRefresh = callbacks.onRefresh) {
                Rows(state, listState, padding, callbacks, chips)
            }
        }
    }
}

@Composable
private fun Bar(
    state: ReportListState,
    openItems: OpenItemsTabState,
    callbacks: ReportListCallbacks,
    onSearch: () -> Unit,
    onFilter: () -> Unit,
) {
    val onTab = openItems.content != null
    val filtered = state.query.types.isNotEmpty()
    FirstScreenBar(stringResource(R.string.app_reports), onBack = callbacks.onBack) {
        AppHeaderActions(
            before = {
                if (!onTab) {
                    PaiIconButton(
                        PaiIcons.search,
                        stringResource(R.string.reports_search),
                        onSearch,
                        Modifier.testTag(ReportsTags.SEARCH),
                    )
                    PaiIconButton(
                        PaiIcons.tune,
                        stringResource(if (filtered) R.string.reports_filters_active else R.string.reports_filter),
                        onFilter,
                        Modifier.testTag(ReportsTags.FILTER),
                        tint = if (filtered) PaiColors.current.accentText else PaiColors.current.on,
                    )
                }
            },
            after = {
                val dismissWords =
                    pluralStringResource(
                        R.plurals.reports_dismiss_suggestions,
                        openItems.suggestions,
                        openItems.suggestions,
                    )
                val markAll = stringResource(R.string.reports_mark_all_read)
                MoreButton(Modifier.testTag(ReportsTags.LIST_MENU)) {
                    if (!onTab) {
                        Item(markAll, PaiIcons.markEmailRead, Modifier.testTag(ReportsTags.MARK_ALL)) {
                            callbacks.onMarkAllRead()
                        }
                    } else if (openItems.suggestions > 0) {
                        Item(dismissWords, PaiIcons.close, Modifier.testTag(ReportsTags.DISMISS_ALL)) {
                            callbacks.onDismissSuggestions()
                        }
                    }
                    ReportProblem()
                }
            },
        )
    }
}

@Composable
private fun SearchBar(
    query: ReportListQuery,
    onQuery: (ReportListQuery) -> Unit,
    onClose: () -> Unit,
) {
    val text = rememberTextFieldState(query.text)
    val current by rememberUpdatedState(query)
    PushedBar(onBack = onClose) {
        PaiField(
            state = text,
            placeholder = stringResource(R.string.reports_search),
            modifier =
                Modifier
                    .padding(end = 12.dp, top = 6.dp, bottom = 6.dp)
                    .focusWhenShown()
                    .testTag(ReportsTags.SEARCH_FIELD),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { onQuery(current.copy(text = text.text.toString().trim())) },
        )
    }
}

/** The tabs, with what the types filter leaves out as chips beside them that take it back. */
@Composable
private fun Chips(
    state: ReportListState,
    openItems: OpenItemsTabState,
    callbacks: ReportListCallbacks,
) {
    val onTab = openItems.content != null
    val unread = state.facets?.unread ?: 0
    ChipRow(Modifier.padding(bottom = 4.dp)) {
        ReportListView.entries.forEach { view ->
            PaiChip(
                viewTitle(view),
                Modifier.testTag(ReportsTags.view(view)),
                selected = !onTab && state.query.view == view,
                count = unread.takeIf { view == ReportListView.Unread && it > 0 },
                onClick = {
                    callbacks.onOpenItems(false)
                    callbacks.onQuery(state.query.copy(view = view))
                },
            )
        }
        PaiChip(
            stringResource(R.string.reports_view_open_items),
            Modifier.testTag(ReportsTags.OPEN_ITEMS),
            selected = onTab,
            count = openItems.open.takeIf { it > 0 },
            onClick = { callbacks.onOpenItems(true) },
        )
        if (!onTab) {
            state.query.types.forEach { type ->
                PaiChip(
                    reportTypeName(type),
                    onRemove = { callbacks.onQuery(state.query.copy(types = state.query.types - type)) },
                )
            }
        }
    }
}

@Composable
private fun viewTitle(view: ReportListView): String =
    stringResource(
        when (view) {
            ReportListView.Inbox -> R.string.reports_view_inbox
            ReportListView.Unread -> R.string.reports_view_unread
            ReportListView.Archive -> R.string.reports_view_archive
        },
    )

@Composable
private fun Rows(
    state: ReportListState,
    listState: LazyListState,
    padding: PaddingValues,
    callbacks: ReportListCallbacks,
    chips: @Composable () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize().testTag(ReportsTags.LIST), state = listState, contentPadding = padding) {
        item(key = "~chips") { chips() }
        when {
            state.reports.isNotEmpty() ->
                itemsIndexed(state.rows, key = { _, row -> row.id }) { index, row ->
                    ReportRowItem(
                        row,
                        state.reports.getOrNull(index)?.kind == DynamicReportKind.Pai,
                        state.reports
                            .getOrNull(index)
                            ?.openItems
                            ?.decisions ?: 0,
                        callbacks,
                        Modifier.animateItem().hairlineAbove(index > 0),
                    )
                }
            !state.loaded && state.loadError == null -> item(key = "~loading") { LoadingText() }
            state.loadError != null && !state.loaded ->
                item(key = "~failed") {
                    EmptyState(
                        PaiIcons.warning,
                        stringResource(R.string.reports_load_failed),
                        state.loadError.orEmpty(),
                        Modifier.testTag(ReportsTags.ERROR),
                        action = NoticeAction(stringResource(R.string.reports_retry), callbacks.onRefresh),
                    )
                }
            else -> item(key = "~empty") { Empty(state.query) }
        }
        if (state.hasMore) {
            item(key = "~more") {
                PaiButton(
                    stringResource(R.string.reports_older),
                    callbacks.onLoadMore,
                    Modifier.fillMaxWidth().padding(16.dp).testTag(ReportsTags.OLDER),
                    style = PaiButtonStyle.Soft,
                )
            }
        }
        state.error?.let { problem ->
            item(key = "~error") {
                Text(
                    problem,
                    style = PaiType.body2,
                    color = PaiColors.current.red.text,
                    modifier = Modifier.padding(16.dp).testTag(ReportsTags.ERROR),
                )
            }
        }
    }
}

@Composable
private fun Empty(query: ReportListQuery) {
    val filtered = query.types.isNotEmpty() || query.text.isNotBlank()
    val inbox = !filtered && query.view == ReportListView.Inbox
    EmptyState(
        PaiIcons.article,
        stringResource(
            when {
                filtered -> R.string.reports_empty_filtered
                inbox -> R.string.reports_empty_inbox
                query.view == ReportListView.Unread -> R.string.reports_empty_unread
                else -> R.string.reports_empty_archive
            },
        ),
        if (inbox) stringResource(R.string.reports_empty_inbox_text) else "",
        Modifier.testTag(ReportsTags.EMPTY),
        hue = PaiHue.Indigo,
    )
}

/** One report: swipe right marks it read (or unread), swipe left archives it; a long press opens the rest at it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportRowItem(
    row: ReportRow,
    isPai: Boolean,
    questions: Int,
    callbacks: ReportListCallbacks,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val current by rememberUpdatedState(row)
    val swipe = rememberSwipeToDismissBoxState()
    swipe.SlideBackAfterSwipe { direction ->
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> callbacks.onToggleRead(current)
            SwipeToDismissBoxValue.EndToStart -> callbacks.onToggleArchived(current)
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
    val readWords = stringResource(if (row.unread) R.string.reports_mark_read else R.string.reports_mark_unread)
    val archiveWords = stringResource(if (row.archived) R.string.reports_unarchive else R.string.reports_archive)
    val moveWords = stringResource(R.string.reports_transfer)
    val deleteWords = stringResource(R.string.reports_delete)
    val source = row.source ?: row.chip
    val whenWords = ServerTime.instant(row.createdAt)?.let { PaiTime.moment(context, it) }
    val asked =
        if (questions > 0) pluralStringResource(R.plurals.reports_questions, questions, questions) else null
    PressMenu(
        items = {
            Item(
                readWords,
                if (row.unread) PaiIcons.markEmailRead else PaiIcons.markEmailUnread,
                Modifier.testTag(ReportsTags.ACTION_READ),
            ) { callbacks.onToggleRead(row) }
            Item(archiveWords, PaiIcons.archive, Modifier.testTag(ReportsTags.ACTION_ARCHIVE)) {
                callbacks.onToggleArchived(row)
            }
            Item(moveWords, PaiIcons.moveItem, Modifier.testTag(ReportsTags.ACTION_TRANSFER)) {
                callbacks.onTransfer(row)
            }
            Item(deleteWords, PaiIcons.delete, Modifier.testTag(ReportsTags.ACTION_DELETE), danger = true) {
                callbacks.onDelete(row)
            }
        },
        modifier = modifier,
    ) { openMenu ->
        SwipeToDismissBox(
            state = swipe,
            backgroundContent = {
                when (swipe.dismissDirection) {
                    SwipeToDismissBoxValue.StartToEnd ->
                        SwipeHint(
                            if (row.unread) PaiIcons.markEmailRead else PaiIcons.markEmailUnread,
                            readWords,
                            PaiColors.current.accentContainer,
                            PaiColors.current.onAccentContainer,
                            atEnd = false,
                        )
                    SwipeToDismissBoxValue.EndToStart ->
                        SwipeHint(PaiIcons.archive, archiveWords, PaiColors.current.green, atEnd = true)
                    SwipeToDismissBoxValue.Settled -> Unit
                }
            },
        ) {
            Box(Modifier.background(PaiColors.current.bg)) {
                PaiRow(
                    title = row.title,
                    leading = {
                        UnreadIcon(PaiIcons.article, if (isPai) PaiHue.Teal else PaiHue.Indigo, row.unread)
                    },
                    second = listOfNotNull(source, whenWords, asked).joinToString(" · "),
                    titleStyle = if (row.unread) PaiType.row.copy(fontWeight = FontWeight.SemiBold) else PaiType.row,
                    atFirstLine = true,
                    titleLines = if (isLargeText()) LARGE_TITLE_LINES else 2,
                    onLongClick = openMenu,
                    onClick = { callbacks.onOpen(row.id) },
                    modifier = Modifier.testTag(ReportsTags.row(row.id)),
                )
            }
        }
    }
}

/** A title is read in full in large text too. */
private const val LARGE_TITLE_LINES = 4
