package com.frederikberg.pai.sessions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.ListEmpty
import com.frederikberg.pai.kit.sessions.SemanticPhase
import com.frederikberg.pai.kit.sessions.SessionActionRules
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
import com.frederikberg.pai.ui.paddingAboveKeyboard
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/** What the session list screen asks of the rest of the app. */
class SessionsCallbacks(
    val actions: SessionActionCallbacks = SessionActionCallbacks(),
    val onBack: () -> Unit = {},
    val onOpenSession: (String) -> Unit = {},
    val onNewSession: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onRefresh: suspend () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onScope: (SessionListScope) -> Unit = {},
    val onHideClosed: (Boolean) -> Unit = {},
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

    data class Banner(
        override val key: String,
        val text: Int,
        val error: Boolean = false,
    ) : Entry

    data class Problem(
        override val key: String,
        val text: String,
    ) : Entry

    data class Empty(
        val text: Int,
    ) : Entry {
        override val key = "~empty"
    }

    data class Failed(
        val message: String,
    ) : Entry {
        override val key = "~failed"
    }

    data class Progress(
        override val key: String,
    ) : Entry

    data class Divider(
        val before: String,
    ) : Entry {
        override val key = "~divider-$before"
    }

    data class Row(
        val item: SessionListItem,
    ) : Entry {
        override val key = item.id
    }
}

private fun entriesOf(
    list: SessionListState,
    content: SessionListContent,
    search: SessionSearchState,
): List<Entry> =
    buildList {
        content.error?.let { add(Entry.Problem("~error", it)) }
        when (content.semanticStatus) {
            SemanticPhase.Searching -> add(Entry.Banner("~semantic", R.string.sessions_searching_meaning))
            SemanticPhase.Unavailable -> add(Entry.Banner("~semantic", R.string.sessions_semantic_unavailable))
            else -> Unit
        }
        if (content.truncated) add(Entry.Banner("~truncated", R.string.sessions_truncated))
        val failed = list.phase as? SessionListPhase.Failed
        when {
            content.empty == ListEmpty.Loading -> add(Entry.Progress("~progress-first"))
            failed != null && !search.isServerFiltered && content.items.isEmpty() -> add(Entry.Failed(failed.message))
            content.empty == ListEmpty.NoSessionsYet -> add(Entry.Empty(R.string.sessions_empty_none))
            content.empty == ListEmpty.NoMatchingSessions -> add(Entry.Empty(R.string.sessions_empty_no_match))
            else -> Unit
        }
        content.items.forEach { item ->
            if (item.startsLessLikely) add(Entry.Divider(item.id))
            add(Entry.Row(item))
        }
        if (content.loadingMore) add(Entry.Progress("~progress-more"))
    }

/**
 * The session list: scope and filters above, the live rows below. Row content follows the server at
 * once while row positions are held while the list is touched, scrolling, or scrolled away from its top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
    list: SessionListState,
    search: SessionSearchState,
    content: SessionListContent,
    now: Instant,
    viewport: SessionViewport?,
    callbacks: SessionsCallbacks,
) {
    var actionsFor by remember { mutableStateOf<Session?>(null) }
    var renameFor by remember { mutableStateOf<Session?>(null) }
    var confirm by remember { mutableStateOf<SessionConfirmation?>(null) }
    BackHandler(enabled = search.open) { callbacks.onSearchOpen(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (search.open) SearchField(search, callbacks) else Text(stringResource(R.string.app_sessions))
                },
                navigationIcon = {
                    IconButton(onClick = { if (search.open) callbacks.onSearchOpen(false) else callbacks.onBack() }) {
                        if (search.open) {
                            Icon(Icons.Filled.Close, stringResource(R.string.sessions_search_close))
                        } else {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (!search.open) {
                        AppHeaderActions(
                            before = {
                                IconButton(
                                    onClick = callbacks.onNewSession,
                                    modifier = Modifier.testTag(SessionsTags.NEW),
                                ) {
                                    Icon(Icons.Filled.Add, stringResource(R.string.sessions_new))
                                }
                            },
                            after = {
                                IconButton(
                                    onClick = callbacks.onSettings,
                                    modifier = Modifier.testTag(SessionsTags.SETTINGS),
                                ) {
                                    Icon(Icons.Filled.Settings, stringResource(R.string.start_settings))
                                }
                            },
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().paddingAboveKeyboard(padding)) {
            ScopeRow(list.scope, callbacks.onScope)
            if (search.open) ModeRow(search, callbacks)
            FilterRow(list, search, callbacks)
            SessionRowList(list, search, content, now, viewport, callbacks, onActions = {
                actionsFor = it
            }, onConfirm = {
                confirm =
                    it
            })
        }
    }
    actionsFor?.let { session ->
        SessionActionsSheet(
            session = session,
            callbacks = callbacks.actions,
            onRename = { renameFor = session },
            onConfirm = { confirm = it },
            onDismiss = { actionsFor = null },
        )
    }
    renameFor?.let { SessionRenameDialog(it, callbacks.actions) { renameFor = null } }
    confirm?.let { SessionConfirmDialog(it, callbacks.actions) { confirm = null } }
}

@Composable
private fun SearchField(
    search: SessionSearchState,
    callbacks: SessionsCallbacks,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    // The field owns its text while it is typed into: a value read back through the store's flow lags the keys.
    var text by remember { mutableStateOf(search.text) }
    TextField(
        value = text,
        onValueChange = {
            text = it
            callbacks.onSearchText(it)
        },
        placeholder = {
            Text(stringResource(if (search.semantic) R.string.sessions_hint_meaning else R.string.sessions_hint_text))
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { callbacks.onSearchCommit() }),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
            ),
        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag(SessionsTags.SEARCH_FIELD),
    )
}

@Composable
private fun ScopeRow(
    scope: SessionListScope,
    onScope: (SessionListScope) -> Unit,
) {
    val labels =
        listOf(
            SessionListScope.Manual to R.string.sessions_scope_manual,
            SessionListScope.Scheduled to R.string.sessions_scope_scheduled,
            SessionListScope.Both to R.string.sessions_scope_both,
        )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        labels.forEachIndexed { index, (choice, label) ->
            SegmentedButton(
                selected = scope == choice,
                onClick = { onScope(choice) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                modifier = Modifier.testTag(SessionsTags.scope(choice.wire)),
            ) { Text(stringResource(label)) }
        }
    }
}

@Composable
private fun ModeRow(
    search: SessionSearchState,
    callbacks: SessionsCallbacks,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        SegmentedButton(
            selected = !search.semantic,
            onClick = { callbacks.onSemantic(false) },
            shape = SegmentedButtonDefaults.itemShape(0, 2),
            modifier = Modifier.testTag(SessionsTags.MODE_TEXT),
        ) { Text(stringResource(R.string.sessions_mode_text)) }
        SegmentedButton(
            selected = search.semantic,
            onClick = { callbacks.onSemantic(true) },
            shape = SegmentedButtonDefaults.itemShape(1, 2),
            modifier = Modifier.testTag(SessionsTags.MODE_MEANING),
        ) { Text(stringResource(R.string.sessions_mode_meaning)) }
    }
}

/** What is set, each clearable with a tap, and the two menus: time window and "hide closed". */
@Composable
private fun FilterRow(
    list: SessionListState,
    search: SessionSearchState,
    callbacks: SessionsCallbacks,
) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (list.hideClosed) {
                AssistChip(
                    onClick = { callbacks.onHideClosed(false) },
                    label = { Text(stringResource(R.string.sessions_closed_hidden)) },
                    trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.sessions_clear_closed_hidden)) },
                    modifier = Modifier.testTag(SessionsTags.HIDE_CLOSED_CHIP),
                )
            }
            search.window?.let { window ->
                val label = windowLabel(window)
                AssistChip(
                    onClick = { callbacks.onWindow(null) },
                    label = { Text(label) },
                    trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.sessions_window_clear, label)) },
                    modifier = Modifier.testTag(SessionsTags.WINDOW_CHIP),
                )
            }
        }
        if (!search.open) {
            IconButton(onClick = { callbacks.onSearchOpen(true) }, modifier = Modifier.testTag(SessionsTags.SEARCH)) {
                Icon(Icons.Filled.Search, stringResource(R.string.sessions_search))
            }
        }
        WindowMenu(search.window, callbacks.onWindow)
        FiltersMenu(list.hideClosed, callbacks.onHideClosed)
    }
}

@Composable
private fun FiltersMenu(
    hideClosed: Boolean,
    onHideClosed: (Boolean) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag(SessionsTags.FILTERS)) {
            Icon(
                Icons.Filled.MoreVert,
                stringResource(if (hideClosed) R.string.sessions_filters_active else R.string.sessions_filters),
                tint =
                    if (hideClosed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sessions_hide_closed)) },
                leadingIcon = { Checkbox(checked = hideClosed, onCheckedChange = null) },
                onClick = {
                    open = false
                    onHideClosed(!hideClosed)
                },
                modifier = Modifier.testTag(SessionsTags.HIDE_CLOSED),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionRowList(
    list: SessionListState,
    search: SessionSearchState,
    content: SessionListContent,
    now: Instant,
    viewport: SessionViewport?,
    callbacks: SessionsCallbacks,
    onActions: (Session) -> Unit,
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
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.firstOrNull() }.collect { first ->
            val key = first?.key as? String
            callbacks.onViewport(
                if (key == null ||
                    key.startsWith("~") ||
                    (first.index == 0 && first.offset == 0)
                ) {
                    null
                } else {
                    SessionViewport(key, -first.offset)
                },
            )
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
            if (hasMore &&
                !loadingMore &&
                last != null &&
                last >= total - LOAD_MORE_LEAD
            ) {
                callbacks.onLoadMore()
            }
        }
    }
    DisposableEffect(Unit) { onDispose(callbacks.onLeave) }

    PullToRefreshBox(
        isRefreshing = refreshing,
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
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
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
                    is Entry.Row ->
                        SwipeableRow(
                            session = entry.item.session,
                            now = now,
                            callbacks = callbacks,
                            onActions = onActions,
                            onConfirm = onConfirm,
                            modifier = Modifier.animateItem(),
                        )
                    is Entry.Banner ->
                        StatusLine(
                            stringResource(entry.text),
                            entry.error,
                            Modifier.testTag(SessionsTags.STATUS),
                        )
                    is Entry.Problem ->
                        StatusLine(
                            stringResource(R.string.sessions_refresh_failed, entry.text),
                            true,
                            Modifier.testTag(SessionsTags.STATUS),
                        )
                    is Entry.Empty ->
                        Box(Modifier.fillMaxWidth().padding(32.dp).testTag(SessionsTags.EMPTY), Alignment.Center) {
                            Text(stringResource(entry.text), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    is Entry.Failed ->
                        Column(
                            Modifier.fillMaxWidth().padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                stringResource(R.string.sessions_load_failed),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                entry.message,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(
                                onClick = { scope.launch { callbacks.onRefresh() } },
                                modifier = Modifier.testTag(SessionsTags.RETRY),
                            ) {
                                Text(stringResource(R.string.sessions_retry))
                            }
                        }
                    is Entry.Progress ->
                        Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() }
                    is Entry.Divider ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = 16.dp,
                                    vertical = 8.dp,
                                ).testTag(SessionsTags.LESS_LIKELY),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                stringResource(R.string.sessions_less_likely),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            HorizontalDivider(Modifier.weight(1f))
                        }
                }
            }
        }
    }
}

@Composable
private fun StatusLine(
    text: String,
    error: Boolean,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    )
}

/**
 * A row with its two swipes. Pinning acts at once (it is undone with the notice's Undo); closing never fires from
 * a swipe, because a swipe made while scrolling must not stop a session's process, so it asks first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableRow(
    session: Session,
    now: Instant,
    callbacks: SessionsCallbacks,
    onActions: (Session) -> Unit,
    onConfirm: (SessionConfirmation) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(session)
    val canClose = SessionActionRules.canClose(session)
    val state = rememberSwipeToDismissBoxState()
    state.SlideBackAfterSwipe { direction ->
        when (direction) {
            SwipeToDismissBoxValue.EndToStart -> callbacks.actions.onTogglePin(current)
            SwipeToDismissBoxValue.StartToEnd -> onConfirm(SessionConfirmation.Close(current))
            SwipeToDismissBoxValue.Settled -> Unit
        }
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = canClose,
        modifier = modifier,
        backgroundContent = {
            val closing = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val label =
                when {
                    closing -> R.string.sessions_swipe_close
                    session.pinnedAt == null -> R.string.sessions_swipe_pin
                    else -> R.string.sessions_swipe_unpin
                }
            val color =
                if (closing) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
            Box(
                Modifier.fillMaxSize().background(color).padding(horizontal = 20.dp),
                contentAlignment = if (closing) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
                }
            }
        },
    ) {
        SessionRow(
            session = session,
            now = now,
            onClick = { callbacks.onOpenSession(session.id) },
            onLongClick = { onActions(session) },
            modifier = Modifier.background(MaterialTheme.colorScheme.surface).testTag(SessionsTags.row(session.id)),
        )
    }
}

private const val INTERACTION_PING_MS = 500L
private const val AWAY_FROM_TOP_DP = 8
private const val LOAD_MORE_LEAD = 8
