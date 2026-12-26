package com.frederikberg.pai.sessions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionListContents
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import java.time.Instant
import java.time.LocalDate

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
    // The day is part of what is read: at midnight "Today" becomes "Earlier".
    val content = remember(list, searchState, LocalDate.now()) { SessionListContents.of(list, searchState) }
    val now = remember(content) { Instant.now() }
    var sheetFor by rememberSaveable { mutableStateOf<String?>(null) }
    val actions = remember(connection) { SessionActions(graph, connection) }

    val callbacks =
        remember(store, search, nav) {
            SessionsCallbacks(
                onBack = nav::back,
                onOpenSession = { nav.openSession(it) },
                onActions = { sheetFor = it },
                onNewSession = { nav.open(Route.NewSession()) },
                onTogglePin = actions::togglePin,
                onClose = actions::close,
                closeNeedsYes = actions::closeNeedsYes,
                onRefresh = store::refreshNow,
                onLoadMore = { if (search.state.value.isServerFiltered) search.loadMore() else store.loadMore() },
                onScope = store::setScope,
                onHideClosed = store::setHideClosed,
                onShowHidden = store::setShowHidden,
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
    sheetFor?.let { id ->
        SessionSheetHost(
            graph,
            connection,
            id,
            nav,
            onFind = { nav.open(Route.Session(id, search = true)) },
            onClose = { sheetFor = null },
        )
    }
}
