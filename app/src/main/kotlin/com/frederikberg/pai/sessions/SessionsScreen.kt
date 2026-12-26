package com.frederikberg.pai.sessions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.ListEmpty
import com.frederikberg.pai.kit.sessions.SemanticPhase
import com.frederikberg.pai.kit.sessions.SessionActionRules
import com.frederikberg.pai.kit.sessions.SessionGroup
import com.frederikberg.pai.kit.sessions.SessionListContent
import com.frederikberg.pai.kit.sessions.SessionListItem
import com.frederikberg.pai.kit.sessions.SessionListPhase
import com.frederikberg.pai.kit.sessions.SessionListScope
import com.frederikberg.pai.kit.sessions.SessionListState
import com.frederikberg.pai.kit.sessions.SessionSearchState
import com.frederikberg.pai.kit.sessions.SessionViewport
import com.frederikberg.pai.kit.sessions.TimeWindow
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.SlideBackAfterSwipe
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiFab
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.markdown.LocalSearchWords
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.Instant

/** What the session list screen asks of the rest of the app. */
class SessionsCallbacks(
    val onBack: () -> Unit = {},
    val onOpenSession: (String) -> Unit = {},
    /** A long press: the sheet with everything that can be done with the session. */
    val onActions: (String) -> Unit = {},
    val onNewSession: () -> Unit = {},
    val onTogglePin: (Session) -> Unit = {},
    val onClose: (Session) -> Unit = {},
    /** True when a close of this session cannot be taken back and so asks first. */
    val closeNeedsYes: (Session) -> Boolean = { false },
    val onRefresh: suspend () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onScope: (SessionListScope) -> Unit = {},
    val onHideClosed: (Boolean) -> Unit = {},
    val onShowHidden: (Boolean) -> Unit = {},
    val onSearchOpen: (Boolean) -> Unit = {},
    val onSearchText: (String) -> Unit = {},
    val onSearchCommit: () -> Unit = {},
    val onSemantic: (Boolean) -> Unit = {},
    val onWindow: (TimeWindow?) -> Unit = {},
    /** A finger is on the list, or lifted from it. */
    val onTouching: (Boolean) -> Unit = {},
    /** The list is moving under the reader. */
    val onInteraction: () -> Unit = {},
    val onAwayFromTop: (Boolean) -> Unit = {},
    /** The row at the top of the screen changed. */
    val onViewport: (SessionViewport?) -> Unit = {},
    /** The list left the screen. */
    val onLeave: () -> Unit = {},
)

/** One thing in the list, keyed so a row keeps its identity as the order changes. */
private sealed interface Entry {
    val key: String

    data object Chips : Entry {
        override val key = "~chips"
    }

    data class Note(
        override val key: String,
        val text: String,
        val error: Boolean = false,
    ) : Entry

    data class Empty(
        val why: ListEmpty,
    ) : Entry {
        override val key = "~empty"
    }

    data class Failed(
        val message: String,
    ) : Entry {
        override val key = "~failed"
    }

    data class Loading(
        override val key: String,
    ) : Entry

    data class Divider(
        val before: String,
    ) : Entry {
        override val key = "~divider-$before"
    }

    data class Heading(
        val group: SessionGroup,
    ) : Entry {
        override val key = "~group-${group.name}"
    }

    data class Row(
        val item: SessionListItem,
        val first: Boolean,
        val group: SessionGroup?,
    ) : Entry {
        override val key = item.id
    }
}

@Composable
private fun entriesOf(
    list: SessionListState,
    content: SessionListContent,
    search: SessionSearchState,
): List<Entry> {
    val refreshFailed = content.error?.let { stringResource(R.string.sessions_refresh_failed, it) }
    val searching = stringResource(R.string.sessions_searching_meaning)
    val unavailable = stringResource(R.string.sessions_semantic_unavailable)
    val truncated = stringResource(R.string.sessions_truncated)
    return buildList {
        add(Entry.Chips)
        refreshFailed?.let { add(Entry.Note("~error", it, error = true)) }
        when (content.semanticStatus) {
            SemanticPhase.Searching -> add(Entry.Note("~semantic", searching))
            SemanticPhase.Unavailable -> add(Entry.Note("~semantic", unavailable))
            else -> Unit
        }
        if (content.truncated) add(Entry.Note("~truncated", truncated))
        val failed = list.phase as? SessionListPhase.Failed
        when {
            content.empty == ListEmpty.Loading -> add(Entry.Loading("~loading-first"))
            failed != null && !search.isServerFiltered && content.items.isEmpty() -> add(Entry.Failed(failed.message))
            content.empty == ListEmpty.NoSessionsYet -> add(Entry.Empty(content.empty))
            content.empty == ListEmpty.NoMatchingSessions -> add(Entry.Empty(content.empty))
            else -> Unit
        }
        var group: SessionGroup? = null
        content.items.forEachIndexed { index, item ->
            group = item.startsGroup ?: group
            if (item.startsLessLikely) add(Entry.Divider(item.id))
            item.startsGroup?.let { add(Entry.Heading(it)) }
            add(Entry.Row(item, first = index == 0 || item.startsGroup != null, group))
        }
        if (content.loadingMore) add(Entry.Loading("~loading-more"))
    }
}

/**
 * The session list: the live rows, their filters as chips under the title, search in place of the title. Row content
 * follows the server at once while row positions are held while the list is touched, scrolling, or scrolled away from
 * its top.
 */
@Composable
fun SessionsScreen(
    list: SessionListState,
    search: SessionSearchState,
    content: SessionListContent,
    now: Instant,
    viewport: SessionViewport?,
    callbacks: SessionsCallbacks,
) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<SessionConfirmation?>(null) }
    val filtered = list.hideClosed || list.showHidden || search.window != null
    BackHandler(enabled = search.open) { callbacks.onSearchOpen(false) }
    PaiScaffold(
        topBar = {
            if (search.open) {
                SearchBar(search, callbacks)
            } else {
                FirstScreenBar(stringResource(R.string.app_sessions), onBack = callbacks.onBack) {
                    AppHeaderActions(
                        before = {
                            PaiIconButton(
                                PaiIcons.search,
                                stringResource(R.string.sessions_search),
                                { callbacks.onSearchOpen(true) },
                                Modifier.testTag(SessionsTags.SEARCH),
                            )
                            PaiIconButton(
                                Sign.Filter.icon,
                                stringResource(
                                    if (filtered) R.string.sessions_filters_active else R.string.sessions_filters,
                                ),
                                { filtering = true },
                                Modifier.testTag(SessionsTags.FILTERS),
                                tint = if (filtered) PaiColors.current.accentText else PaiColors.current.on,
                            )
                        },
                        after = { MoreButton(Modifier.testTag(SessionsTags.MORE)) { ReportProblem() } },
                    )
                }
            }
        },
        fab =
            if (search.open) {
                null
            } else {
                {
                    PaiFab(
                        Sign.Add.icon,
                        stringResource(R.string.sessions_new),
                        callbacks.onNewSession,
                        Modifier.testTag(SessionsTags.NEW),
                        text = stringResource(R.string.sessions_new),
                    )
                }
            },
    ) { padding ->
        // What was searched for is marked where it stands in a name.
        val words =
            if (search.open) {
                search.committed
                    .split(
                        ' ',
                    ).filter { it.length >= SHORTEST_MARKED }
            } else {
                emptyList()
            }
        CompositionLocalProvider(LocalSearchWords provides words) {
            SessionRowList(list, search, content, now, viewport, padding, callbacks) { confirm = it }
        }
    }
    if (filtering) {
        SessionFiltersSheet(
            hideClosed = list.hideClosed,
            showHidden = list.showHidden,
            window = search.window,
            onHideClosed = callbacks.onHideClosed,
            onShowHidden = callbacks.onShowHidden,
            onWindow = callbacks.onWindow,
            onDismiss = { filtering = false },
        )
    }
    confirm?.let { asked ->
        SessionConfirmDialog(asked, onYes = { callbacks.onClose(asked.session) }, onDismiss = { confirm = null })
    }
}

/** Shorter words stand in many names and say nothing about why a session was found. */
private const val SHORTEST_MARKED = 3

@Composable
private fun SearchBar(
    search: SessionSearchState,
    callbacks: SessionsCallbacks,
) {
    // The field owns its text while it is typed into: a value read back through the store's flow lags the keys.
    val state = rememberTextFieldState(search.text)
    val report by rememberUpdatedState(callbacks.onSearchText)
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.drop(1).collect { report(it) } }
    PushedBar(onBack = { callbacks.onSearchOpen(false) }) {
        PaiField(
            state = state,
            placeholder =
                stringResource(
                    if (search.semantic) R.string.sessions_hint_meaning else R.string.sessions_hint_text,
                ),
            modifier =
                Modifier
                    .padding(
                        end = 12.dp,
                        top = 6.dp,
                        bottom = 6.dp,
                    ).focusWhenShown()
                    .testTag(SessionsTags.SEARCH_FIELD),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            onKeyboardAction = { callbacks.onSearchCommit() },
        )
    }
}

/** What is on screen in the chips: which sessions, what is filtered out, and while searching how. */
@Composable
private fun Chips(
    list: SessionListState,
    search: SessionSearchState,
    callbacks: SessionsCallbacks,
) {
    ChipRow {
        if (search.open) {
            PaiChip(
                stringResource(R.string.sessions_mode_text),
                Modifier.testTag(SessionsTags.MODE_TEXT),
                selected = !search.semantic,
                onClick = { callbacks.onSemantic(false) },
            )
            PaiChip(
                stringResource(R.string.sessions_mode_meaning),
                Modifier.testTag(SessionsTags.MODE_MEANING),
                selected = search.semantic,
                onClick = { callbacks.onSemantic(true) },
            )
        } else if (list.scope != SessionListScope.Manual || list.rows.any(SessionListScope.Scheduled::includes)) {
            ScopeChips(list.scope, callbacks.onScope)
        }
        if (list.hideClosed) {
            val words = stringResource(R.string.sessions_closed_hidden)
            PaiChip(
                words,
                Modifier.testTag(SessionsTags.HIDE_CLOSED_CHIP),
                onRemove = { callbacks.onHideClosed(false) },
            )
        }
        if (list.showHidden) {
            PaiChip(
                stringResource(R.string.sessions_hidden_shown),
                Modifier.testTag(SessionsTags.SHOW_HIDDEN_CHIP),
                onRemove = { callbacks.onShowHidden(false) },
            )
        }
        search.window?.let { window ->
            PaiChip(
                windowLabel(window),
                Modifier.testTag(SessionsTags.WINDOW_CHIP),
                onRemove = { callbacks.onWindow(null) },
            )
        }
    }
}

/** "Yours" and "Scheduled", each on or off; one of them always is. */
@Composable
private fun ScopeChips(
    scope: SessionListScope,
    onScope: (SessionListScope) -> Unit,
) {
    val yours = scope != SessionListScope.Scheduled
    val scheduled = scope != SessionListScope.Manual

    fun choose(
        own: Boolean,
        tasks: Boolean,
    ) {
        when {
            own && tasks -> onScope(SessionListScope.Both)
            own -> onScope(SessionListScope.Manual)
            tasks -> onScope(SessionListScope.Scheduled)
        }
    }
    PaiChip(
        stringResource(R.string.sessions_yours),
        Modifier.testTag(SessionsTags.scope("manual")),
        icon = PaiIcons.check.takeIf { yours },
        selected = yours,
        onClick = { choose(!yours, scheduled) },
    )
    PaiChip(
        stringResource(R.string.sessions_scheduled),
        Modifier.testTag(SessionsTags.scope("scheduled")),
        icon = PaiIcons.check.takeIf { scheduled },
        selected = scheduled,
        onClick = { choose(yours, !scheduled) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionRowList(
    list: SessionListState,
    search: SessionSearchState,
    content: SessionListContent,
    now: Instant,
    viewport: SessionViewport?,
    padding: PaddingValues,
    callbacks: SessionsCallbacks,
    onConfirm: (SessionConfirmation) -> Unit,
) {
    val entries = entriesOf(list, content, search)
    // Where the reader stopped, by row identity: the order may have settled while the screen was away.
    val listState =
        remember {
            val index = viewport?.let { v -> entries.indexOfFirst { it.key == v.sessionId } } ?: -1
            LazyListState(maxOf(index, 0), if (index >= 0) viewport?.offsetPx ?: 0 else 0)
        }
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    val scrolling = listState.isScrollInProgress
    LaunchedEffect(scrolling) {
        while (scrolling) {
            callbacks.onInteraction()
            delay(INTERACTION_PING_MS)
        }
    }
    val awayThreshold = with(LocalDensity.current) { AWAY_FROM_TOP_DP.dp.roundToPx() }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > awayThreshold }
            .collect(callbacks.onAwayFromTop)
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.firstOrNull {
                (it.key as? String)?.startsWith(
                    "~",
                ) == false
            }
        }.collect { first ->
            val key = first?.key as? String
            val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            callbacks.onViewport(if (key == null || atTop) null else SessionViewport(key, -first.offset))
        }
    }
    val hasMore = content.hasMore
    val loadingMore = content.loadingMore
    LaunchedEffect(listState, hasMore, loadingMore) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index to listState.layoutInfo.totalItemsCount
        }.collect { (last, total) ->
            if (hasMore && !loadingMore && last != null && last >= total - LOAD_MORE_LEAD) callbacks.onLoadMore()
        }
    }
    DisposableEffect(Unit) { onDispose(callbacks.onLeave) }

    PaiRefresh(
        refreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                try {
                    callbacks.onRefresh()
                } finally {
                    refreshing = false
                }
            }
        },
    ) {
        LazyColumn(
            state = listState,
            contentPadding = padding,
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag(SessionsTags.LIST)
                    .pointerInput(Unit) {
                        // Watches without consuming: the order is held for as long as a finger is down.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            callbacks.onTouching(true)
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                            callbacks.onTouching(false)
                        }
                    },
        ) {
            items(entries, key = { it.key }) { entry ->
                when (entry) {
                    Entry.Chips -> Chips(list, search, callbacks)
                    is Entry.Row ->
                        SwipeableRow(
                            session = entry.item.session,
                            now = now,
                            first = entry.first,
                            saysWaiting = entry.group != SessionGroup.Waiting,
                            callbacks = callbacks,
                            onConfirm = onConfirm,
                            modifier = Modifier.animateItem(),
                        )
                    is Entry.Heading -> SectionLabel(groupLabel(entry.group), Modifier.animateItem())
                    is Entry.Note ->
                        Text(
                            entry.text,
                            style = PaiType.body2,
                            color = if (entry.error) PaiColors.current.red.text else PaiColors.current.on2,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .semantics { liveRegion = LiveRegionMode.Polite }
                                    .testTag(SessionsTags.STATUS),
                        )
                    is Entry.Empty -> EmptyList(entry.why, callbacks)
                    is Entry.Failed ->
                        EmptyState(
                            Sign.Warning.icon,
                            stringResource(R.string.sessions_load_failed),
                            entry.message,
                            action =
                                NoticeAction(stringResource(R.string.sessions_retry)) {
                                    scope.launch { callbacks.onRefresh() }
                                },
                        )
                    is Entry.Loading -> LoadingText()
                    is Entry.Divider ->
                        Text(
                            stringResource(R.string.sessions_less_likely),
                            style = PaiType.label,
                            color = PaiColors.current.on2,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
                                    .testTag(SessionsTags.LESS_LIKELY),
                        )
                }
            }
        }
    }
}

@Composable
private fun groupLabel(group: SessionGroup): String =
    stringResource(
        when (group) {
            SessionGroup.Waiting -> R.string.sessions_state_blocked
            SessionGroup.Pinned -> R.string.sessions_group_pinned
            SessionGroup.Today -> R.string.sessions_group_today
            SessionGroup.Earlier -> R.string.sessions_group_earlier
        },
    )

@Composable
private fun EmptyList(
    why: ListEmpty,
    callbacks: SessionsCallbacks,
) {
    val none = why == ListEmpty.NoSessionsYet
    EmptyState(
        if (none) Sign.Session.icon else PaiIcons.search,
        stringResource(if (none) R.string.sessions_empty_none else R.string.sessions_empty_no_match),
        stringResource(if (none) R.string.sessions_empty_none_text else R.string.sessions_empty_no_match_text),
        Modifier.testTag(SessionsTags.EMPTY),
        action = if (none) NoticeAction(stringResource(R.string.sessions_new), callbacks.onNewSession) else null,
    )
}

/**
 * A row with its two swipes: right pins, left closes. Both act at once and are undone from the message, except a close
 * that cannot be taken back, which asks first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableRow(
    session: Session,
    now: Instant,
    first: Boolean,
    saysWaiting: Boolean,
    callbacks: SessionsCallbacks,
    onConfirm: (SessionConfirmation) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(session)
    val state = rememberSwipeToDismissBoxState()
    state.SlideBackAfterSwipe { direction ->
        when (direction) {
            SwipeToDismissBoxValue.StartToEnd -> callbacks.onTogglePin(current)
            SwipeToDismissBoxValue.EndToStart ->
                if (callbacks.closeNeedsYes(current)) {
                    onConfirm(SessionConfirmation.Close(current))
                } else {
                    callbacks.onClose(current)
                }
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromEndToStart = SessionActionRules.canClose(session),
        modifier = modifier.hairlineAbove(!first),
        backgroundContent = { SwipeBackground(state.dismissDirection, session.pinnedAt != null) },
    ) {
        SessionRow(
            session = session,
            now = now,
            onClick = { callbacks.onOpenSession(session.id) },
            onLongClick = { callbacks.onActions(session.id) },
            saysWaiting = saysWaiting,
            modifier = Modifier.background(PaiColors.current.bg).testTag(SessionsTags.row(session.id)),
        )
    }
}

@Composable
private fun SwipeBackground(
    direction: SwipeToDismissBoxValue,
    pinned: Boolean,
) {
    if (direction == SwipeToDismissBoxValue.Settled) return
    val colors = PaiColors.current
    val closing = direction == SwipeToDismissBoxValue.EndToStart
    val (fill, ink) =
        if (closing) colors.red.container to colors.red.text else colors.accentContainer to colors.onAccentContainer
    Box(
        Modifier.fillMaxSize().background(fill).padding(horizontal = 20.dp),
        contentAlignment = if (closing) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaiIcon(if (closing) Sign.CloseSession.icon else Sign.Pin.icon, null, tint = ink)
            Text(
                stringResource(
                    when {
                        closing -> R.string.sessions_swipe_close
                        pinned -> R.string.sessions_swipe_unpin
                        else -> R.string.sessions_swipe_pin
                    },
                ),
                style = PaiType.label,
                color = ink,
            )
        }
    }
}

private const val INTERACTION_PING_MS = 500L
private const val AWAY_FROM_TOP_DP = 8
private const val LOAD_MORE_LEAD = 8
