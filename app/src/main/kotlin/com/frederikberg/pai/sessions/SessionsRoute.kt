package com.frederikberg.pai.sessions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionAction
import com.frederikberg.pai.kit.sessions.SessionListContents
import com.frederikberg.pai.kit.sessions.SessionListEvent
import com.frederikberg.pai.kit.sessions.SessionListStore
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import kotlinx.coroutines.launch
import java.time.Instant

/** The session list wired to the connection's stores. */
@Composable
fun SessionsRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    val store = remember(connection) { graph.sessionList(connection) }
    val search = remember(connection) { graph.sessionSearch(connection) }
    val list by store.state.collectAsState()
    val searchState by search.state.collectAsState()
    val content = remember(list, searchState) { SessionListContents.of(list, searchState) }
    val now = remember(content) { Instant.now() }
    val resources = LocalResources.current

    LaunchedEffect(store) {
        store.events.collect { event ->
            when (event) {
                is SessionListEvent.Failed ->
                    graph.notices.show(
                        event.message,
                        resources.getString(R.string.sessions_notice_retry),
                    ) { retry(store, event) }
                is SessionListEvent.CompactStarted ->
                    graph.notices.show(
                        resources.getString(
                            if (event.alreadyRunning) {
                                R.string.sessions_notice_compacting_already
                            } else {
                                R.string.sessions_notice_compacting
                            },
                        ),
                    )
            }
        }
    }

    val callbacks =
        remember(store, search, nav) {
            SessionsCallbacks(
                actions =
                    SessionActionCallbacks(
                        onTogglePin = { session ->
                            val pinning = session.pinnedAt == null
                            val taken = store.togglePinned(session.id)
                            graph.appScope.launch {
                                if (taken.await()) {
                                    graph.notices.show(
                                        resources.getString(
                                            if (pinning) {
                                                R.string.sessions_notice_pinned
                                            } else {
                                                R.string.sessions_notice_unpinned
                                            },
                                        ),
                                        resources.getString(R.string.sessions_notice_undo),
                                    ) { store.togglePinned(session.id) }
                                }
                            }
                        },
                        onClose = { store.close(it.id) },
                        onCompactAndClose = { store.compactAndClose(it.id) },
                        onDelete = { store.delete(it.id) },
                        onResume = { store.resume(it.id) },
                        onImagesAsText = { session, on -> store.setImagesAsText(session.id, on) },
                        onRename = { session, title, follow -> store.saveRename(session.id, title, follow) },
                    ),
                onBack = nav::back,
                onOpenSession = { nav.openSession(it) },
                onNewSession = { nav.open(Route.NewSession()) },
                onSettings = { nav.open(Route.Settings) },
                onRefresh = store::refreshNow,
                onLoadMore = { if (search.state.value.isServerFiltered) search.loadMore() else store.loadMore() },
                onScope = store::setScope,
                onHideClosed = store::setHideClosed,
                onSearchOpen = search::setOpen,
                onSearchText = search::updateText,
                onSearchCommit = search::commitNow,
                onSemantic = search::setSemantic,
                onWindow = search::setWindow,
                onTouching = store::setTouching,
                onInteraction = store::noteInteraction,
                onAwayFromTop = store::setAwayFromTop,
                onViewport = { store.viewport = it },
                onLeave = store::releaseHold,
            )
        }
    SessionsScreen(list, searchState, content, now, remember { store.viewport }, callbacks)
}

/** Does again what failed. A pin that failed was put back, so asking for the pin toggle again repeats it. */
private fun retry(
    store: SessionListStore,
    event: SessionListEvent.Failed,
) {
    when (event.action) {
        SessionAction.Pin -> store.togglePinned(event.sessionId)
        // A refused change left the row as it was, so asking for the opposite of what it shows repeats it.
        SessionAction.ImagesAsText ->
            store.state.value.rows
                .firstOrNull { it.id == event.sessionId }
                ?.let { store.setImagesAsText(it.id, !it.imagesAsText) }
        SessionAction.Close -> store.close(event.sessionId)
        SessionAction.CompactAndClose -> store.compactAndClose(event.sessionId)
        SessionAction.Delete -> store.delete(event.sessionId)
        SessionAction.Resume -> store.resume(event.sessionId)
    }
}
