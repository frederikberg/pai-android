package com.frederikberg.pai.todos.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.CalendarDialog
import com.frederikberg.pai.kit.todos.CalendarNotice
import com.frederikberg.pai.kit.todos.CalendarRows
import com.frederikberg.pai.todos.calendarStore
import com.frederikberg.pai.todos.todosStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

/**
 * The Calendar section of [connection]: the section itself, or the connect flow while one is open. The section is
 * read again every half minute while the app is in front, so a held link or a finished disconnect shows up.
 */
@Composable
fun CalendarRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.calendarStore(connection) }
    val todos = remember(graph, connection) { graph.todosStore(connection) }
    val state by store.state.collectAsState()
    val todosState by todos.state.collectAsState()
    val inFront by graph.lifecycle.inFront.collectAsState()
    val scope = graph.appScope

    LaunchedEffect(todos) { if (todos.state.value.me == null) todos.loadMe() }
    LaunchedEffect(store, inFront) {
        if (inFront) {
            while (true) {
                store.load()
                delay(REFRESH_MS)
            }
        }
    }
    val words = state.notice?.let { noticeWords(it) }
    LaunchedEffect(state.notice) {
        if (words != null) {
            graph.notices.show(words)
            store.noticeShown()
        }
    }

    var passwordFor by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    val now = remember(state.overview) { Instant.now() }
    val me = todosState.me
    val lists = me?.lists.orEmpty().filter { it.canChange && !it.archived }
    val defaultList = me?.prefs?.defaultListId?.takeIf { id -> lists.any { it.id == id } } ?: lists.firstOrNull()?.id
    val form = state.connect
    state.overview
        ?.accounts
        ?.firstOrNull { it.id == removing }
        ?.let { account ->
            RemoveAccountDialog(
                account,
                onConfirm = {
                    removing = null
                    scope.launch { store.removeAccount(account) }
                },
                onDismiss = { removing = null },
            )
        }
    if (form != null) {
        CalendarConnectScreen(
            form = form,
            context = ConnectContext(lists, me?.tags.orEmpty(), state.overview),
            actions =
                ConnectActions(
                    onEdit = store::edit,
                    onSignIn = { password -> scope.launch { store.connectAccount(password) } },
                    onUseAccount = { account -> scope.launch { store.continueWith(account) } },
                    onRemoveAccount = { account -> removing = account.id },
                    onRenewPassword = { password -> scope.launch { store.renewPassword(password) } },
                    onReloadCalendars = { scope.launch { store.reloadCalendars() } },
                    onChooseCalendar = { scope.launch { store.chooseCalendar() } },
                    onChooseScope = { scope.launch { store.chooseScope() } },
                    onChooseExisting = { scope.launch { store.chooseExisting(it) } },
                    onRefreshPreview = { scope.launch { store.refreshPreview() } },
                    onStart = { scope.launch { store.start() } },
                    onBack = store::back,
                    onLeave = { scope.launch { store.cancelConnect() } },
                ),
        )
        return
    }

    CalendarScreen(
        state = state,
        listNames = me?.lists.orEmpty().associate { it.id to it.name },
        now = now,
        actions =
            CalendarActions(
                onBack = onBack,
                onRetry = { scope.launch { store.load() } },
                onConnect = { store.openConnect(defaultList) },
                onUseAccount = { account ->
                    store.openConnect(defaultList)
                    scope.launch { store.continueWith(account) }
                },
                onResume = { scope.launch { store.resume(it) } },
                onSync = { scope.launch { store.syncNow(it) } },
                onPause = { link, paused -> scope.launch { store.setPaused(link, paused) } },
                onDisconnect = { scope.launch { store.askDisconnect(it) } },
                onSettle = { link, apply -> scope.launch { store.settleHold(link, apply) } },
                onMakeTodo = { link, uid -> scope.launch { store.makeTodo(link, uid) } },
                onLoadActivity = { scope.launch { store.loadActivity(it.id) } },
                onUndoLine = { link, line -> scope.launch { store.undoLine(link, line) } },
                onUndoSince = { scope.launch { store.askUndoSince(it) } },
                onNewPassword = {
                    store.dismissFailure(it.id)
                    passwordFor = it.id
                },
                onRemoveAccount = { removing = it.id },
                onDismissFailure = store::dismissFailure,
                onRevealed = store::revealed,
            ),
    )

    when (val dialog = state.dialog) {
        is CalendarDialog.Disconnect ->
            DisconnectDialog(
                dialog,
                { remove -> scope.launch { store.confirmDisconnect(remove) } },
                store::dismissDialog,
            )
        is CalendarDialog.UndoSince ->
            UndoSinceDialog(
                dialog,
                zone = CalendarRows.zoneOf(state.overview?.timezone.orEmpty()),
                onPick = { scope.launch { store.countUndoSince(it) } },
                onConfirm = { scope.launch { store.confirmUndoSince() } },
                onDismiss = store::dismissDialog,
            )
        null -> Unit
    }
    state.overview
        ?.accounts
        ?.firstOrNull { it.id == passwordFor }
        ?.let { account ->
            PasswordDialog(
                account = account,
                failure = state.failures[account.id],
                busy = account.id in state.busy,
                onSend = { password ->
                    scope.launch { if (store.updatePassword(account, password)) passwordFor = null }
                },
                onDismiss = { passwordFor = null },
            )
        }
}

/** What just happened, in a sentence for the snackbar. */
@Composable
private fun noticeWords(notice: CalendarNotice): String =
    when (notice) {
        is CalendarNotice.CalendarCreated -> stringResource(R.string.todos_cal_note_created, notice.name)
        CalendarNotice.Started -> stringResource(R.string.todos_cal_note_started)
        CalendarNotice.Synced -> stringResource(R.string.todos_cal_note_synced)
        CalendarNotice.SyncBusy -> stringResource(R.string.todos_cal_note_busy)
        is CalendarNotice.SyncFailed ->
            notice.detail?.let { stringResource(R.string.todos_cal_note_sync_failed_with, it) }
                ?: stringResource(R.string.todos_cal_note_sync_failed)
        CalendarNotice.Paused -> stringResource(R.string.todos_cal_note_paused)
        CalendarNotice.Resumed -> stringResource(R.string.todos_cal_note_resumed)
        is CalendarNotice.Disconnected ->
            stringResource(if (notice.removing) R.string.todos_cal_note_removing else R.string.todos_cal_note_left)
        CalendarNotice.LineUndone -> stringResource(R.string.todos_cal_note_line_undone)
        is CalendarNotice.SinceUndone ->
            pluralStringResource(R.plurals.todos_cal_note_since_undone, notice.changes, notice.changes)
        is CalendarNotice.MadeTodo ->
            stringResource(
                R.string.todos_cal_note_made_todo,
                notice.title ?: stringResource(R.string.todos_cal_that_event),
            )
        is CalendarNotice.NoTodoMade ->
            stringResource(
                R.string.todos_cal_note_no_todo,
                notice.title ?: stringResource(R.string.todos_cal_that_event),
            )
        is CalendarNotice.Resolved ->
            if (notice.changed > 0) {
                pluralStringResource(R.plurals.todos_cal_note_resolved_changed, notice.changed, notice.changed)
            } else {
                stringResource(R.string.todos_cal_note_resolved)
            }
        CalendarNotice.PasswordUpdated -> stringResource(R.string.todos_cal_note_password)
        CalendarNotice.AccountRemoved -> stringResource(R.string.todos_cal_note_account_removed)
    }

private const val REFRESH_MS = 30_000L
