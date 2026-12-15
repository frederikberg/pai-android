package com.frederikberg.pai.notifications

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.notifications.NotificationFilter
import com.frederikberg.pai.kit.notifications.NotificationsState
import com.frederikberg.pai.kit.notifications.SourceChoice
import com.frederikberg.pai.kit.notifications.channelIn
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.theme.PaiColors
import java.time.Instant

object NotificationsTags {
    const val SCREEN = "notifications-screen"
    const val LIST = "notifications-list"
    const val FILTER_BAR = "notifications-filter-bar"
    const val UNREAD_TOGGLE = "notifications-unread-toggle"
    const val MARK_SHOWN = "notifications-mark-shown"
    const val MORE = "notifications-more"
    const val SETTINGS = "notifications-settings"
    const val HINT = "notifications-hint"
    const val SHOW_ALL = "notifications-show-all"
    const val EMPTY = "notifications-empty"
    const val ERROR = "notifications-error"
    const val OLDER = "notifications-older"
    const val GONE = "notifications-gone"
    const val ACTION_TOGGLE_READ = "notifications-action-toggle-read"
    const val BELL = "notifications-bell"

    fun row(id: String) = "notifications-row-$id"

    fun kind(id: String) = "notifications-kind-$id"

    fun source(choice: SourceChoice) = "notifications-source-${choice.wire}"
}

/** What the screen asks for; the route wires each to the store. */
class NotificationsCallbacks(
    val onBack: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onKind: (String) -> Unit,
    val onSource: (SourceChoice) -> Unit,
    val onUnreadOnly: (Boolean) -> Unit,
    val onMarkShownRead: () -> Unit,
    val onRefresh: () -> Unit,
    val onLoadMore: () -> Unit,
    val rows: NotificationRowCallbacks,
)

/**
 * The notification centre: the filter bar (an Unread-only switch, then All and one chip per kind with rows in
 * the inbox, each with its unread count spelled as such), the Sessions sub-choice for the owner, and the rows newest first.
 * [listState] belongs to the list shown now: the route builds a new one for another filter, so a new list
 * starts at its top. [expanded] names the rows opened in place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    state: NotificationsState,
    listState: LazyListState,
    expanded: Set<String>,
    refreshing: Boolean,
    callbacks: NotificationsCallbacks,
    snackbarHost: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Scaffold(
        modifier = modifier.testTag(NotificationsTags.SCREEN),
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.notifications_title)) },
                navigationIcon = {
                    IconButton(onClick = callbacks.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    AppHeaderActions(
                        withBell = false,
                        after = {
                            IconButton(
                                onClick = callbacks.onMarkShownRead,
                                enabled = state.shownUnread > 0,
                                modifier = Modifier.testTag(NotificationsTags.MARK_SHOWN),
                            ) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription =
                                        stringResource(
                                            if (state.filter.kindId == NotificationFilter.ALL) {
                                                R.string.notifications_mark_all_read
                                            } else {
                                                R.string.notifications_mark_these_read
                                            },
                                        ),
                                )
                            }
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag(NotificationsTags.MORE),
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.notifications_more),
                                )
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.notifications_settings)) },
                                    onClick = {
                                        menuOpen = false
                                        callbacks.onOpenSettings()
                                    },
                                    modifier = Modifier.testTag(NotificationsTags.SETTINGS),
                                )
                            }
                        },
                    )
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            FilterBar(state, callbacks)
            if (state.offersSourceChoice) SourceChoiceRow(state.filter.source, callbacks.onSource)
            if (state.hiddenUnread >
                0
            ) {
                HiddenUnreadHint(state.hiddenUnread) { callbacks.onKind(NotificationFilter.ALL) }
            }
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = callbacks.onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.rows.isNotEmpty() -> Rows(state, listState, expanded, callbacks)
                    state.loadError != null && !state.loaded ->
                        LoadError(
                            state.loadError.orEmpty(),
                            callbacks.onRefresh,
                        )
                    !state.loaded -> Message(stringResource(R.string.notifications_loading))
                    else -> Message(emptyText(state), NotificationsTags.EMPTY)
                }
            }
        }
    }
}

@Composable
private fun FilterBar(
    state: NotificationsState,
    callbacks: NotificationsCallbacks,
) {
    val allLabel = stringResource(R.string.notifications_filter_all)
    val chips = listOf(NotificationFilter.ALL to allLabel) + state.feedKinds.map { it.id to it.label.ifBlank { it.id } }
    val selected = chips.indexOfFirst { it.first == state.filter.kindId }.coerceAtLeast(0)
    val barState = rememberLazyListState()
    // A remembered chip may sit past the edge of a sideways-scrolling row; bring it in view.
    LaunchedEffect(selected, chips.size) { barState.scrollToItem((selected - 1).coerceAtLeast(0)) }
    LazyRow(
        state = barState,
        modifier = Modifier.fillMaxWidth().testTag(NotificationsTags.FILTER_BAR),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item(key = "~unread") {
            // A switch, not a chip: it narrows what the kind chips list, where a chip picks one kind.
            val unreadOnly = state.filter.unreadOnly
            Row(
                Modifier
                    .toggleable(
                        value = unreadOnly,
                        role = Role.Switch,
                        onValueChange = callbacks.onUnreadOnly,
                    ).padding(start = 4.dp)
                    .testTag(NotificationsTags.UNREAD_TOGGLE),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.notifications_filter_unread_only),
                    style = MaterialTheme.typography.labelLarge,
                )
                Switch(checked = unreadOnly, onCheckedChange = null)
            }
        }
        item(key = "~divider") { VerticalDivider(Modifier.height(24.dp)) }
        items(chips, key = { it.first }) { (id, label) ->
            val count = if (id == NotificationFilter.ALL) state.unread else state.unreadByChannel[id] ?: 0
            FilterChip(
                selected = id == state.filter.kindId,
                onClick = { callbacks.onKind(id) },
                label = {
                    Text(
                        if (count >
                            0
                        ) {
                            stringResource(R.string.notifications_filter_kind_unread, label, count)
                        } else {
                            label
                        },
                        maxLines = 1,
                    )
                },
                modifier = Modifier.testTag(NotificationsTags.kind(id)),
            )
        }
    }
}

@Composable
private fun SourceChoiceRow(
    source: SourceChoice,
    onSource: (SourceChoice) -> Unit,
) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.notifications_source_label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SourceChoice.entries.forEachIndexed { index, choice ->
                SegmentedButton(
                    selected = source == choice,
                    onClick = { onSource(choice) },
                    shape = SegmentedButtonDefaults.itemShape(index, SourceChoice.entries.size),
                    modifier = Modifier.testTag(NotificationsTags.source(choice)),
                ) {
                    Text(
                        stringResource(
                            when (choice) {
                                SourceChoice.Any -> R.string.notifications_source_any
                                SourceChoice.Scheduled -> R.string.notifications_source_scheduled
                                SourceChoice.NotScheduled -> R.string.notifications_source_not_scheduled
                            },
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** Names the unread rows the filter hides, so the bell and the list never disagree silently. */
@Composable
private fun HiddenUnreadHint(
    count: Int,
    onShowAll: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(NotificationsTags.HINT),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            pluralStringResource(R.plurals.notifications_hidden_unread, count, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onShowAll, modifier = Modifier.testTag(NotificationsTags.SHOW_ALL)) {
            Text(stringResource(R.string.notifications_show_all))
        }
    }
}

@Composable
private fun emptyText(state: NotificationsState): String {
    val kind = state.kindLabel?.lowercase(Locale.current.platformLocale)
    val unread = state.filter.unreadOnly
    return when {
        kind != null && unread -> stringResource(R.string.notifications_empty_unread_kind, kind)
        kind != null -> stringResource(R.string.notifications_empty_kind, kind)
        unread -> stringResource(R.string.notifications_empty_unread)
        else -> stringResource(R.string.notifications_empty)
    }
}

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
        Text(text, color = PaiColors.roles.error, modifier = Modifier.testTag(NotificationsTags.ERROR))
        Button(onClick = onRetry) { Text(stringResource(R.string.notifications_retry)) }
    }
}

/** How far from the end the reader is when the next page starts loading: a screen or two before the edge. */
private const val LOAD_AHEAD_ROWS = 15

@Composable
private fun Rows(
    state: NotificationsState,
    listState: LazyListState,
    expanded: Set<String>,
    callbacks: NotificationsCallbacks,
) {
    val now = remember(state.rows) { Instant.now() }
    // Older pages load before the reader arrives at the end, never at the edge.
    LaunchedEffect(listState, state.rows.size, state.hasMore) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index ?: 0
        }.collect { last ->
            if (state.hasMore && last >= state.rows.size - LOAD_AHEAD_ROWS) callbacks.onLoadMore()
        }
    }
    LazyColumn(Modifier.fillMaxSize().testTag(NotificationsTags.LIST), state = listState) {
        items(state.rows, key = { it.id }) { row ->
            NotificationRow(row, row.channelIn(state.feedKinds), now, row.id in expanded, callbacks.rows)
            HorizontalDivider()
        }
        if (state.loadingMore) {
            item(key = "~older") {
                Text(
                    stringResource(R.string.notifications_loading_older),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(12.dp).testTag(NotificationsTags.OLDER),
                )
            }
        }
    }
}
