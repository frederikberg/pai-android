package com.frederikberg.pai.notifications

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.notifications.NotificationTarget
import com.frederikberg.pai.kit.notifications.isUnread
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import kotlinx.coroutines.launch

/** The settings page of the notification kinds, which the screen's menu leads to. */
const val NOTIFICATION_SETTINGS_CATEGORY = "notifications"

/**
 * The notification centre wired to the connection. [focusId] is a row a link named: it is brought to the
 * top and opened the way a tap opens it. Marking these read offers Undo for as long as the snackbar shows.
 */
@Composable
fun NotificationsRoute(
    graph: AppGraph,
    connection: Connection,
    focusId: String?,
    nav: AppNavigator,
) {
    val store = remember(graph, connection) { graph.notificationsStore(connection) }
    val state by store.state.collectAsState()
    val notice by store.notice.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    var expanded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var refreshing by remember { mutableStateOf(false) }

    DisposableEffect(store) {
        store.setAttached(true)
        onDispose { store.setAttached(false) }
    }
    // The list is read once; coming back to it takes over what changed meanwhile without moving the rows.
    LaunchedEffect(store) { if (store.state.value.loaded) store.refreshLoadedRows() else store.ensureLoaded() }
    LaunchedEffect(notice) {
        notice?.let {
            snackbar.showSnackbar(it)
            store.clearNotice()
        }
    }

    val open: (PaiNotification) -> Unit = { row ->
        store.launch { markRead(row.id) }
        when (val target = NotificationTarget.of(row)) {
            is NotificationTarget.Session -> nav.openSession(target.sessionId, target.messageId, target.notificationId)
            is NotificationTarget.Link -> nav.openLink(target.link)
            is NotificationTarget.InPlace -> expanded = if (row.id in expanded) expanded - row.id else expanded + row.id
        }
    }
    LaunchedEffect(focusId) {
        if (focusId != null) {
            store.ensureLoaded()
            store.reveal(focusId)?.let(open)
        }
    }

    val markShown: () -> Unit = {
        scope.launch {
            val change = store.async { markShownRead() }.await() ?: return@launch
            if (change.marked > 0) {
                val answer =
                    snackbar.showSnackbar(
                        resources.getString(R.string.notifications_marked_read, change.marked),
                        actionLabel =
                            if (change.ids.isEmpty()) {
                                null
                            } else {
                                resources.getString(
                                    R.string.notifications_undo,
                                )
                            },
                        duration = SnackbarDuration.Long,
                    )
                if (answer == SnackbarResult.ActionPerformed) store.async { undoMarkRead(change.ids) }.await()
            }
        }
    }

    // Every way of changing one row's mark (swipe, long-press menu, accessibility action) offers the reverse.
    val toggleRead: (PaiNotification) -> Unit = { row ->
        scope.launch {
            val wasUnread = row.isUnread
            store.async { if (wasUnread) markRead(row.id) else markUnread(row.id) }.await()
            snackbar.currentSnackbarData?.dismiss()
            val answer =
                snackbar.showSnackbar(
                    resources.getString(
                        if (wasUnread) {
                            R.string.notifications_marked_one_read
                        } else {
                            R.string.notifications_marked_one_unread
                        },
                    ),
                    actionLabel = resources.getString(R.string.notifications_undo),
                    duration = SnackbarDuration.Long,
                )
            if (answer == SnackbarResult.ActionPerformed) {
                store.async { if (wasUnread) markUnread(row.id) else markRead(row.id) }.await()
            }
        }
    }

    val callbacks =
        NotificationsCallbacks(
            onBack = nav::back,
            onOpenSettings = { nav.open(Route.SettingsPage(NOTIFICATION_SETTINGS_CATEGORY)) },
            onKind = { store.launch { setKind(it) } },
            onSource = { store.launch { setSource(it) } },
            onUnreadOnly = { store.launch { setUnreadOnly(it) } },
            onMarkShownRead = markShown,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    try {
                        store.async { reload() }.await()
                    } finally {
                        refreshing = false
                    }
                }
            },
            onLoadMore = { store.launch { loadMore() } },
            rows =
                NotificationRowCallbacks(
                    onOpen = open,
                    onToggleRead = { row -> toggleRead(row) },
                ),
        )
    // Another filter is another list, which starts at its top.
    val listState = key(state.identity) { rememberLazyListState() }
    NotificationsScreen(state, listState, expanded.toSet(), refreshing, callbacks, snackbar)
}
