package com.frederikberg.pai.notifications

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.notifications.NotificationFilter
import com.frederikberg.pai.kit.notifications.NotificationsState
import com.frederikberg.pai.kit.notifications.SourceChoice
import com.frederikberg.pai.kit.notifications.channelIn
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import java.time.Instant

object NotificationsTags {
    const val SCREEN = "notifications-screen"
    const val LIST = "notifications-list"
    const val FILTER_BAR = "notifications-filter-bar"
    const val FILTERS = "notifications-filters"
    const val UNREAD_TOGGLE = "notifications-unread-toggle"
    const val ALL = "notifications-all"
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

    fun more(id: String) = "notifications-row-more-$id"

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
    val onExpand: (String) -> Unit,
    val rows: NotificationRowCallbacks,
)

/**
 * The notification centre: All and Unread as chips under the title, the kind and source filters in a sheet (each
 * active one a chip that takes it back), and the rows newest first. [listState] belongs to the list shown now:
 * the route builds a new one for another filter, so a new list starts at its top. [expanded] names the rows
 * opened in place.
 */
@Composable
fun NotificationsScreen(
    state: NotificationsState,
    listState: LazyListState,
    expanded: Set<String>,
    refreshing: Boolean,
    callbacks: NotificationsCallbacks,
    modifier: Modifier = Modifier,
) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    val filtered =
        state.filter.kindId != NotificationFilter.ALL ||
            (state.offersSourceChoice && state.filter.source != SourceChoice.Any)
    val markWords =
        stringResource(
            if (state.filter.kindId == NotificationFilter.ALL) {
                R.string.notifications_mark_all_read
            } else {
                R.string.notifications_mark_these_read
            },
        )
    val settingsWords = stringResource(R.string.notifications_settings)
    PaiScaffold(
        modifier = modifier.testTag(NotificationsTags.SCREEN),
        topBar = {
            FirstScreenBar(stringResource(R.string.notifications_title), onBack = callbacks.onBack) {
                AppHeaderActions(
                    withBell = false,
                    before = {
                        PaiIconButton(
                            PaiIcons.tune,
                            stringResource(
                                if (filtered) {
                                    R.string.notifications_filters_active
                                } else {
                                    R.string.notifications_filters
                                },
                            ),
                            { filtering = true },
                            Modifier.testTag(NotificationsTags.FILTERS),
                            tint = if (filtered) PaiColors.current.accentText else PaiColors.current.on,
                        )
                    },
                    after = {
                        MoreButton(Modifier.testTag(NotificationsTags.MORE)) {
                            Item(
                                markWords,
                                PaiIcons.markEmailRead,
                                Modifier.testTag(NotificationsTags.MARK_SHOWN),
                                enabled = state.shownUnread > 0,
                                onClick = callbacks.onMarkShownRead,
                            )
                            Item(
                                settingsWords,
                                PaiIcons.settings,
                                Modifier.testTag(NotificationsTags.SETTINGS),
                                onClick = callbacks.onOpenSettings,
                            )
                            ReportProblem()
                        }
                    },
                )
            }
        },
    ) { padding ->
        PaiRefresh(refreshing = refreshing, onRefresh = callbacks.onRefresh) {
            Rows(state, listState, padding, expanded, callbacks)
        }
    }
    if (filtering) FilterSheet(state, callbacks) { filtering = false }
}

@Composable
private fun Chips(
    state: NotificationsState,
    callbacks: NotificationsCallbacks,
) {
    Column(Modifier.testTag(NotificationsTags.FILTER_BAR)) {
        ChipRow(Modifier.padding(bottom = 4.dp)) {
            val unreadOnly = state.filter.unreadOnly
            PaiChip(
                stringResource(R.string.notifications_filter_all),
                Modifier.testTag(NotificationsTags.ALL),
                selected = !unreadOnly,
                onClick = { callbacks.onUnreadOnly(false) },
            )
            PaiChip(
                stringResource(R.string.notifications_filter_unread),
                Modifier.testTag(NotificationsTags.UNREAD_TOGGLE),
                selected = unreadOnly,
                count = state.unread.takeIf { it > 0 },
                onClick = { callbacks.onUnreadOnly(true) },
            )
            if (state.filter.kindId != NotificationFilter.ALL) {
                PaiChip(
                    state.kindLabel?.ifBlank { null } ?: state.filter.kindId,
                    onRemove = { callbacks.onKind(NotificationFilter.ALL) },
                )
            }
            if (state.offersSourceChoice && state.filter.source != SourceChoice.Any) {
                PaiChip(sourceWords(state.filter.source), onRemove = { callbacks.onSource(SourceChoice.Any) })
            }
        }
        if (state.hiddenUnread > 0) HiddenUnreadHint(state.hiddenUnread) { callbacks.onKind(NotificationFilter.ALL) }
    }
}

@Composable
private fun sourceWords(choice: SourceChoice): String =
    stringResource(
        when (choice) {
            SourceChoice.Any -> R.string.notifications_source_any
            SourceChoice.Scheduled -> R.string.notifications_source_scheduled
            SourceChoice.NotScheduled -> R.string.notifications_source_not_scheduled
        },
    )

@Composable
private fun FilterSheet(
    state: NotificationsState,
    callbacks: NotificationsCallbacks,
    onDismiss: () -> Unit,
) {
    PaiSheet(onDismiss = onDismiss, title = stringResource(R.string.notifications_filters_title)) { sheet ->
        val all = stringResource(R.string.notifications_filter_all)
        ChipRow {
            (listOf(NotificationFilter.ALL to all) + state.feedKinds.map { it.id to it.label.ifBlank { it.id } })
                .forEach { (id, label) ->
                    val count = if (id == NotificationFilter.ALL) state.unread else state.unreadByChannel[id] ?: 0
                    PaiChip(
                        label,
                        Modifier.testTag(NotificationsTags.kind(id)),
                        selected = id == state.filter.kindId,
                        count = count.takeIf { it > 0 },
                        onClick = { sheet.close { callbacks.onKind(id) } },
                    )
                }
        }
        if (state.offersSourceChoice) {
            SectionLabel(stringResource(R.string.notifications_source_label))
            ChipRow {
                SourceChoice.entries.forEach { choice ->
                    PaiChip(
                        sourceWords(choice),
                        Modifier.testTag(NotificationsTags.source(choice)),
                        selected = state.filter.source == choice,
                        onClick = { callbacks.onSource(choice) },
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
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).testTag(NotificationsTags.HINT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(R.plurals.notifications_hidden_unread, count, count),
            style = PaiType.body2,
            color = PaiColors.current.on2,
            modifier = Modifier.weight(1f),
        )
        PaiButton(
            stringResource(R.string.notifications_show_all),
            onShowAll,
            Modifier.testTag(NotificationsTags.SHOW_ALL),
            style = PaiButtonStyle.Text,
        )
    }
}

/** How far from the end the reader is when the next page starts loading: a screen or two before the edge. */
private const val LOAD_AHEAD_ROWS = 15

@Composable
private fun Rows(
    state: NotificationsState,
    listState: LazyListState,
    padding: PaddingValues,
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
    LazyColumn(Modifier.fillMaxSize().testTag(NotificationsTags.LIST), state = listState, contentPadding = padding) {
        item(key = "~chips") { Chips(state, callbacks) }
        when {
            state.rows.isNotEmpty() ->
                itemsIndexed(state.rows, key = { _, row -> row.id }) { index, row ->
                    NotificationRow(
                        row,
                        row.channelIn(state.feedKinds),
                        now,
                        row.id in expanded,
                        callbacks.rows,
                        onExpand = { callbacks.onExpand(row.id) },
                        modifier = Modifier.animateItem().hairlineAbove(index > 0),
                    )
                }
            state.loadError != null && !state.loaded ->
                item(key = "~failed") {
                    EmptyState(
                        PaiIcons.warning,
                        stringResource(R.string.notifications_load_failed),
                        state.loadError.orEmpty(),
                        Modifier.testTag(NotificationsTags.ERROR),
                        action = NoticeAction(stringResource(R.string.notifications_retry), callbacks.onRefresh),
                    )
                }
            !state.loaded -> item(key = "~loading") { LoadingText() }
            else -> item(key = "~empty") { Empty(state) }
        }
        if (state.loadingMore) {
            item(key = "~older") { LoadingText(Modifier.testTag(NotificationsTags.OLDER)) }
        }
    }
}

@Composable
private fun Empty(state: NotificationsState) {
    val kind = state.kindLabel
    val unread = state.filter.unreadOnly
    val title =
        when {
            kind != null && unread -> stringResource(R.string.notifications_empty_unread_kind, kind)
            kind != null -> stringResource(R.string.notifications_empty_kind, kind)
            unread -> stringResource(R.string.notifications_empty_unread)
            else -> stringResource(R.string.notifications_empty)
        }
    EmptyState(
        PaiIcons.notifications,
        title,
        stringResource(R.string.notifications_empty_text),
        Modifier.testTag(NotificationsTags.EMPTY),
        hue = PaiHue.Rose,
    )
}
