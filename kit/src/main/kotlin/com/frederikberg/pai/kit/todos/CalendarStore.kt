package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarAccountCreate
import com.frederikberg.pai.contract.CalendarAccountUpdate
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.contract.CalendarCreate
import com.frederikberg.pai.contract.CalendarDisconnectAnswer
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarLinkCreate
import com.frederikberg.pai.contract.CalendarLinkOptions
import com.frederikberg.pai.contract.CalendarLinkOptionsRequest
import com.frederikberg.pai.contract.CalendarLinkState
import com.frederikberg.pai.contract.CalendarLinkUpdate
import com.frederikberg.pai.contract.CalendarOverview
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.CalendarResolveRequest
import com.frederikberg.pai.contract.CalendarStartRequest
import com.frederikberg.pai.contract.CalendarSyncAnswer
import com.frederikberg.pai.contract.CalendarUndoAnswer
import com.frederikberg.pai.contract.CalendarUndoRequest
import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.kit.api.connectCalendarAccount
import com.frederikberg.pai.kit.api.createCalendarCalendar
import com.frederikberg.pai.kit.api.createCalendarLink
import com.frederikberg.pai.kit.api.deleteCalendarAccount
import com.frederikberg.pai.kit.api.disconnectCalendarLink
import com.frederikberg.pai.kit.api.getCalendarActivity
import com.frederikberg.pai.kit.api.getCalendarCalendars
import com.frederikberg.pai.kit.api.getTodoCalendar
import com.frederikberg.pai.kit.api.previewCalendarLink
import com.frederikberg.pai.kit.api.resolveCalendarLink
import com.frederikberg.pai.kit.api.startCalendarLink
import com.frederikberg.pai.kit.api.syncCalendarLink
import com.frederikberg.pai.kit.api.undoCalendarLink
import com.frederikberg.pai.kit.api.undoTodoChange
import com.frederikberg.pai.kit.api.updateCalendarAccount
import com.frederikberg.pai.kit.api.updateCalendarLink
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** The calls the Calendar section makes; [ApiCalendarRemote] is the real one. */
interface CalendarRemote {
    suspend fun overview(): CalendarOverview

    suspend fun connect(request: CalendarAccountCreate): CalendarAccount

    suspend fun updateAccount(
        id: String,
        request: CalendarAccountUpdate,
    ): CalendarAccount

    suspend fun deleteAccount(id: String): CalendarAccount

    suspend fun calendars(accountId: String): List<CalendarInfo>

    suspend fun createCalendar(
        accountId: String,
        name: String,
    ): CalendarInfo

    suspend fun createLink(request: CalendarLinkCreate): CalendarLink

    suspend fun updateLink(
        id: String,
        request: CalendarLinkUpdate,
    ): CalendarLink

    suspend fun disconnect(
        id: String,
        removeEvents: Boolean,
        dryRun: Boolean,
    ): CalendarDisconnectAnswer

    suspend fun preview(linkId: String): CalendarPreview

    suspend fun start(
        linkId: String,
        request: CalendarStartRequest,
    ): CalendarSyncAnswer

    suspend fun resolve(
        linkId: String,
        request: CalendarResolveRequest,
    ): CalendarSyncAnswer

    suspend fun sync(linkId: String): CalendarSyncAnswer

    suspend fun activity(linkId: String): List<CalendarActivityLine>

    suspend fun undoSince(
        linkId: String,
        request: CalendarUndoRequest,
    ): CalendarUndoAnswer

    /** Takes back one applied change as the new change [undoId]: the Undo on one activity line. */
    suspend fun undoChange(
        changeId: String,
        undoId: String,
    ): TodoApplyResult
}

class ApiCalendarRemote(
    private val api: ApiClient,
) : CalendarRemote {
    override suspend fun overview() = api.getTodoCalendar()

    override suspend fun connect(request: CalendarAccountCreate) = api.connectCalendarAccount(request)

    override suspend fun updateAccount(
        id: String,
        request: CalendarAccountUpdate,
    ) = api.updateCalendarAccount(id, request)

    override suspend fun deleteAccount(id: String) = api.deleteCalendarAccount(id)

    override suspend fun calendars(accountId: String) = api.getCalendarCalendars(accountId).calendars

    override suspend fun createCalendar(
        accountId: String,
        name: String,
    ) = api.createCalendarCalendar(accountId, CalendarCreate(name))

    override suspend fun createLink(request: CalendarLinkCreate) = api.createCalendarLink(request)

    override suspend fun updateLink(
        id: String,
        request: CalendarLinkUpdate,
    ) = api.updateCalendarLink(id, request)

    override suspend fun disconnect(
        id: String,
        removeEvents: Boolean,
        dryRun: Boolean,
    ) = api.disconnectCalendarLink(id, removeEvents, dryRun)

    override suspend fun preview(linkId: String) = api.previewCalendarLink(linkId)

    override suspend fun start(
        linkId: String,
        request: CalendarStartRequest,
    ) = api.startCalendarLink(linkId, request)

    override suspend fun resolve(
        linkId: String,
        request: CalendarResolveRequest,
    ) = api.resolveCalendarLink(linkId, request)

    override suspend fun sync(linkId: String) = api.syncCalendarLink(linkId)

    override suspend fun activity(linkId: String) = api.getCalendarActivity(linkId).lines

    override suspend fun undoSince(
        linkId: String,
        request: CalendarUndoRequest,
    ) = api.undoCalendarLink(linkId, request)

    override suspend fun undoChange(
        changeId: String,
        undoId: String,
    ) = api.undoTodoChange(changeId, undoId)
}

/**
 * A refusal or failure to show: [code] is the server's refusal code (`calendar_sign_in`, `preview_stale`, ...)
 * when it gave one, [message] its sentence or the transport's. A screen words the codes it knows and shows
 * [message] for the rest.
 */
data class CalendarFailure(
    val code: String?,
    val message: String,
    val unreachable: Boolean = false,
)

internal fun Throwable.toFailure(): CalendarFailure =
    when (this) {
        is ApiError.Detail -> CalendarFailure(code, message.orEmpty())
        is ApiError -> CalendarFailure(null, userMessage, unreachable = this is ApiError.Transport)
        else -> CalendarFailure(null, message.orEmpty())
    }

/** The four steps of connecting a calendar. */
enum class ConnectStep { Account, Calendar, Scope, Review }

/**
 * The connect flow's state. The account's password is not here: the screen holds it while the person types and
 * hands it to [CalendarStore.connectAccount], which sends it and keeps nothing.
 */
data class ConnectForm(
    val step: ConnectStep = ConnectStep.Account,
    val url: String = "",
    val username: String = "",
    val account: CalendarAccount? = null,
    val calendars: List<CalendarInfo> = emptyList(),
    /** The calendar's url; null means a new calendar named [newName]. */
    val chosen: String? = null,
    val newName: String = DEFAULT_CALENDAR_NAME,
    /** The calendar the flow created, for the sentence that says an empty one now exists. */
    val created: CalendarInfo? = null,
    val listId: String? = null,
    val tag: String = "",
    val options: CalendarLinkOptions = CalendarLinkOptions(),
    /** The link made at step 3; list and tag are fixed from then on. */
    val link: CalendarLink? = null,
    val preview: CalendarPreview? = null,
    /** `leave` or `from_today`: what happens to events already in the calendar. */
    val existing: String = "leave",
    val besideOther: Boolean = false,
    val busy: Boolean = false,
    val failure: CalendarFailure? = null,
    /** A start was refused because the calendar or todos moved; [preview] is the new reading to look at. */
    val previewChanged: Boolean = false,
) {
    val chosenCalendar: CalendarInfo? get() = calendars.firstOrNull { it.url == chosen }

    companion object {
        const val DEFAULT_CALENDAR_NAME = "Todos"
    }
}

/** A confirmation that needs the server's counts first. */
sealed interface CalendarDialog {
    /** Disconnect: [events] is how many events a removal would delete (null while counting). */
    data class Disconnect(
        val link: CalendarLink,
        val events: Int? = null,
        val failure: CalendarFailure? = null,
        val busy: Boolean = false,
    ) : CalendarDialog

    /** Undo since: pick a line of [lines], then read [counts] before confirming. */
    data class UndoSince(
        val link: CalendarLink,
        val lines: List<CalendarActivityLine>,
        val from: CalendarActivityLine? = null,
        val counts: CalendarUndoAnswer? = null,
        val failure: CalendarFailure? = null,
        val busy: Boolean = false,
    ) : CalendarDialog
}

/** What just happened, for a screen to word. */
sealed interface CalendarNotice {
    data class CalendarCreated(
        val name: String,
    ) : CalendarNotice

    data object Started : CalendarNotice

    data object Synced : CalendarNotice

    data object SyncBusy : CalendarNotice

    data class SyncFailed(
        val detail: String?,
    ) : CalendarNotice

    data object Paused : CalendarNotice

    data object Resumed : CalendarNotice

    data class Disconnected(
        val removing: Boolean,
    ) : CalendarNotice

    data object LineUndone : CalendarNotice

    data class SinceUndone(
        val changes: Int,
    ) : CalendarNotice

    data object MadeTodo : CalendarNotice

    data object Resolved : CalendarNotice

    data object PasswordUpdated : CalendarNotice

    data object AccountRemoved : CalendarNotice
}

data class CalendarState(
    val overview: CalendarOverview? = null,
    val loaded: Boolean = false,
    /** The first read failed and nothing is held to show. */
    val failed: CalendarFailure? = null,
    val connect: ConnectForm? = null,
    /** Links and accounts with a request in flight, so a second press does nothing. */
    val busy: Set<String> = emptySet(),
    /** The failure of the last action on a link or account, by its id. */
    val failures: Map<String, CalendarFailure> = emptyMap(),
    val activity: Map<String, List<CalendarActivityLine>> = emptyMap(),
    val dialog: CalendarDialog? = null,
    val notice: CalendarNotice? = null,
) {
    fun link(id: String): CalendarLink? = overview?.links?.firstOrNull { it.id == id }
}

/**
 * The Calendar section of Todos: the person's CalDAV accounts and links, the connect flow with its mandatory
 * preview, and what a link does afterwards (sync now, pause, undo, disconnect). Every call is the person's own
 * request; nothing here is queued, so a failure is shown at once and the screen offers the press again.
 */
class CalendarStore(
    private val remote: CalendarRemote,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val _state = MutableStateFlow(CalendarState())
    val state: StateFlow<CalendarState> = _state.asStateFlow()

    // ---- reading

    /** Reads the section; a failed read keeps what was held. */
    suspend fun load() {
        try {
            val overview = remote.overview()
            _state.update { it.copy(overview = overview, loaded = true, failed = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.update { it.copy(loaded = true, failed = if (it.overview == null) e.toFailure() else null) }
        }
    }

    suspend fun loadActivity(linkId: String) {
        try {
            val lines = remote.activity(linkId)
            _state.update { it.copy(activity = it.activity + (linkId to lines)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            fail(linkId, e)
        }
    }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    fun dismissFailure(id: String) = _state.update { it.copy(failures = it.failures - id) }

    // ---- connecting

    fun openConnect(defaultListId: String?) =
        _state.update { it.copy(connect = ConnectForm(listId = defaultListId)) }

    /** Opens the flow at its preview for a link that was made and never started. */
    suspend fun resume(link: CalendarLink) {
        val overview = _state.value.overview
        _state.update {
            it.copy(
                connect =
                    ConnectForm(
                        step = ConnectStep.Review,
                        account = overview?.accounts?.firstOrNull { a -> a.id == link.accountId },
                        chosen = link.calendarUrl,
                        listId = link.listId,
                        tag = link.tag.orEmpty(),
                        options = link.options,
                        link = link,
                        busy = true,
                    ),
            )
        }
        readPreview(link.id)
    }

    fun edit(change: (ConnectForm) -> ConnectForm) =
        _state.update { s -> s.connect?.let { s.copy(connect = change(it).copy(failure = null)) } ?: s }

    fun back() =
        edit {
            it.copy(
                step =
                    when (it.step) {
                        ConnectStep.Review -> ConnectStep.Scope
                        ConnectStep.Scope -> ConnectStep.Calendar
                        else -> ConnectStep.Account
                    },
                previewChanged = false,
            )
        }

    /**
     * Step 1: signs in and lists the account's calendars. The password is sent and not kept; on a refusal the
     * screen still holds what was typed. True when the flow moved on.
     */
    suspend fun connectAccount(password: String): Boolean {
        val form = _state.value.connect ?: return false
        if (form.busy) return false
        setForm { it.copy(busy = true, failure = null) }
        val account =
            try {
                remote.connect(CalendarAccountCreate(form.url.trim(), form.username.trim(), password))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                setForm { it.copy(busy = false, failure = e.toFailure()) }
                return false
            }
        val (calendars, failure) = readCalendars(account.id)
        setForm {
            it.copy(
                busy = false,
                account = account,
                calendars = calendars,
                chosen = null,
                step = ConnectStep.Calendar,
                failure = failure,
            )
        }
        load()
        return true
    }

    suspend fun reloadCalendars() {
        val account = _state.value.connect?.account ?: return
        setForm { it.copy(busy = true, failure = null) }
        val (calendars, failure) = readCalendars(account.id)
        setForm { it.copy(busy = false, calendars = calendars, failure = failure) }
    }

    private suspend fun readCalendars(accountId: String): Pair<List<CalendarInfo>, CalendarFailure?> =
        try {
            remote.calendars(accountId) to null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            emptyList<CalendarInfo>() to e.toFailure()
        }

    /** Step 2: a chosen calendar is used as it is; "new" creates the empty calendar now, once. */
    suspend fun chooseCalendar() {
        val form = _state.value.connect ?: return
        val account = form.account ?: return
        if (form.busy) return
        if (form.chosen != null) {
            setForm { it.copy(step = ConnectStep.Scope) }
            return
        }
        setForm { it.copy(busy = true, failure = null) }
        try {
            val made = remote.createCalendar(account.id, form.newName.trim())
            setForm {
                it.copy(
                    busy = false,
                    calendars = it.calendars + made,
                    chosen = made.url,
                    created = made,
                    step = ConnectStep.Scope,
                )
            }
            _state.update { it.copy(notice = CalendarNotice.CalendarCreated(made.name)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            setForm { it.copy(busy = false, failure = e.toFailure()) }
        }
    }

    /** Step 3: makes the link (nothing is written yet), or keeps the one made, then reads the preview. */
    suspend fun chooseScope() {
        val form = _state.value.connect ?: return
        val account = form.account ?: return
        val calendar = form.chosen ?: return
        val list = form.listId ?: return
        if (form.busy) return
        setForm { it.copy(busy = true, failure = null) }
        try {
            val link =
                form.link?.also { held ->
                    if (held.options != form.options) {
                        remote.updateLink(
                            held.id,
                            CalendarLinkUpdate(options = form.options.asRequest(), paused = null),
                        )
                    }
                } ?: remote.createLink(
                    CalendarLinkCreate(
                        accountId = account.id,
                        calendarUrl = calendar,
                        list = list,
                        tag = form.tag.trim().ifEmpty { null },
                        options = form.options.asRequest(),
                    ),
                )
            setForm { it.copy(link = link.copy(options = form.options), step = ConnectStep.Review) }
            readPreview(link.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            setForm { it.copy(busy = false, failure = e.toFailure()) }
        }
    }

    suspend fun refreshPreview() {
        val link = _state.value.connect?.link ?: return
        setForm { it.copy(busy = true, failure = null, previewChanged = false) }
        readPreview(link.id)
    }

    private suspend fun readPreview(linkId: String, changed: Boolean = false) {
        try {
            val preview = remote.preview(linkId)
            setForm { it.copy(busy = false, preview = preview, previewChanged = changed) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            setForm { it.copy(busy = false, failure = e.toFailure()) }
        }
    }

    /**
     * Step 4: starts syncing with the preview the person read. A refusal because things moved reads the new
     * preview and stays on this step to be read again.
     */
    suspend fun start() {
        val form = _state.value.connect ?: return
        val link = form.link ?: return
        val preview = form.preview ?: return
        if (form.busy) return
        setForm { it.copy(busy = true, failure = null) }
        try {
            val answer =
                remote.start(link.id, CalendarStartRequest(preview.id, form.existing, form.besideOther))
            _state.update { it.copy(connect = null, notice = noticeOf(answer, CalendarNotice.Started)) }
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (e is ApiError.Detail && e.code == PREVIEW_STALE) {
                readPreview(link.id, changed = true)
            } else {
                setForm { it.copy(busy = false, failure = e.toFailure()) }
            }
        }
    }

    /** Leaves the flow. A link made and not started is taken down again; nothing was written to either side. */
    suspend fun cancelConnect() {
        val link = _state.value.connect?.link
        _state.update { it.copy(connect = null) }
        if (link != null) {
            try {
                remote.disconnect(link.id, removeEvents = false, dryRun = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                // It stays listed as "not started", where it can be resumed or removed.
            }
        }
        load()
    }

    /** Leaves the flow and keeps a link made at step 3 as "not started". */
    fun closeConnect() = _state.update { it.copy(connect = null) }

    private fun setForm(change: (ConnectForm) -> ConnectForm) =
        _state.update { s -> s.connect?.let { s.copy(connect = change(it)) } ?: s }

    // ---- one link

    suspend fun syncNow(link: CalendarLink) =
        act(link.id) {
            val answer = remote.sync(link.id)
            _state.update { it.copy(notice = noticeOf(answer, CalendarNotice.Synced)) }
        }

    suspend fun setPaused(
        link: CalendarLink,
        paused: Boolean,
    ) = act(link.id) {
        remote.updateLink(link.id, CalendarLinkUpdate(options = null, paused = paused))
        _state.update { it.copy(notice = if (paused) CalendarNotice.Paused else CalendarNotice.Resumed) }
    }

    /**
     * Settles a held link with the pass it stopped: [apply] puts it through as planned now, otherwise the todos
     * are kept and the calendar is put back.
     */
    suspend fun settleHold(
        link: CalendarLink,
        apply: Boolean,
    ) = act(link.id) {
        val stopped = link.hold?.preview ?: remote.preview(link.id)
        remote.resolve(link.id, CalendarResolveRequest(stopped.id, if (apply) "apply" else "keep_todos", null))
        _state.update { it.copy(notice = CalendarNotice.Resolved) }
    }

    /** Turns one left-alone event into a todo. */
    suspend fun makeTodo(
        link: CalendarLink,
        uid: String,
    ) = act(link.id) {
        val fresh = remote.preview(link.id)
        remote.resolve(link.id, CalendarResolveRequest(fresh.id, "apply", listOf(uid)))
        _state.update { it.copy(notice = CalendarNotice.MadeTodo) }
    }

    suspend fun undoLine(
        link: CalendarLink,
        line: CalendarActivityLine,
    ) {
        val change = line.changeId ?: return
        act(link.id) {
            remote.undoChange(change, newId())
            _state.update { it.copy(notice = CalendarNotice.LineUndone) }
            loadActivity(link.id)
        }
    }

    // ---- passwords and accounts

    /** Sends a new password for [account]; true when the server accepted it. The password is not kept. */
    suspend fun updatePassword(
        account: CalendarAccount,
        password: String,
    ): Boolean {
        if (account.id in _state.value.busy) return false
        var done = false
        act(account.id) {
            remote.updateAccount(account.id, CalendarAccountUpdate(password = password))
            _state.update { it.copy(notice = CalendarNotice.PasswordUpdated) }
            done = true
        }
        return done
    }

    suspend fun removeAccount(account: CalendarAccount) =
        act(account.id) {
            remote.deleteAccount(account.id)
            _state.update { it.copy(notice = CalendarNotice.AccountRemoved) }
        }

    // ---- confirmations with counts first

    suspend fun askDisconnect(link: CalendarLink) {
        _state.update { it.copy(dialog = CalendarDialog.Disconnect(link)) }
        // A link that was never started made no events: nothing to count.
        if (link.state == CalendarLinkState.Preview) {
            updateDialog<CalendarDialog.Disconnect> { it.copy(events = 0) }
            return
        }
        try {
            val counted = remote.disconnect(link.id, removeEvents = true, dryRun = true)
            updateDialog<CalendarDialog.Disconnect> { it.copy(events = counted.events) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            updateDialog<CalendarDialog.Disconnect> { it.copy(failure = e.toFailure()) }
        }
    }

    suspend fun confirmDisconnect(removeEvents: Boolean) {
        val dialog = _state.value.dialog as? CalendarDialog.Disconnect ?: return
        if (dialog.busy) return
        updateDialog<CalendarDialog.Disconnect> { it.copy(busy = true, failure = null) }
        try {
            remote.disconnect(dialog.link.id, removeEvents, dryRun = false)
            _state.update { it.copy(dialog = null, notice = CalendarNotice.Disconnected(removeEvents)) }
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            updateDialog<CalendarDialog.Disconnect> { it.copy(busy = false, failure = e.toFailure()) }
        }
    }

    suspend fun askUndoSince(link: CalendarLink) {
        _state.update { it.copy(dialog = CalendarDialog.UndoSince(link, emptyList(), busy = true)) }
        try {
            val lines = remote.activity(link.id)
            _state.update { it.copy(activity = it.activity + (link.id to lines)) }
            updateDialog<CalendarDialog.UndoSince> {
                it.copy(
                    lines =
                        lines.filter { l ->
                            l.seqBefore != null
                        },
                    busy = false,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            updateDialog<CalendarDialog.UndoSince> { it.copy(busy = false, failure = e.toFailure()) }
        }
    }

    /** The point to undo from is chosen: the server counts what that would take back. */
    suspend fun countUndoSince(from: CalendarActivityLine) {
        val dialog = _state.value.dialog as? CalendarDialog.UndoSince ?: return
        val seq = from.seqBefore ?: return
        updateDialog<CalendarDialog.UndoSince> { it.copy(from = from, counts = null, busy = true, failure = null) }
        try {
            val counts = remote.undoSince(dialog.link.id, CalendarUndoRequest(seq, dryRun = true))
            updateDialog<CalendarDialog.UndoSince> {
                if (it.from ==
                    from
                ) {
                    it.copy(counts = counts, busy = false)
                } else {
                    it
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            updateDialog<CalendarDialog.UndoSince> { it.copy(busy = false, failure = e.toFailure()) }
        }
    }

    suspend fun confirmUndoSince() {
        val dialog = _state.value.dialog as? CalendarDialog.UndoSince ?: return
        val seq = dialog.from?.seqBefore ?: return
        if (dialog.busy || dialog.counts == null) return
        updateDialog<CalendarDialog.UndoSince> { it.copy(busy = true, failure = null) }
        try {
            remote.undoSince(dialog.link.id, CalendarUndoRequest(seq, dryRun = false, changeId = newId()))
            _state.update { it.copy(dialog = null, notice = CalendarNotice.SinceUndone(dialog.counts.changes)) }
            load()
            loadActivity(dialog.link.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            updateDialog<CalendarDialog.UndoSince> { it.copy(busy = false, failure = e.toFailure()) }
        }
    }

    fun dismissDialog() = _state.update { it.copy(dialog = null) }

    // ---- plumbing

    private inline fun <reified D : CalendarDialog> updateDialog(change: (D) -> D) =
        _state.update { s -> (s.dialog as? D)?.let { s.copy(dialog = change(it)) } ?: s }

    /** Runs one action on a link or account: one at a time, its failure kept for the card, the section read again. */
    private suspend fun act(
        id: String,
        block: suspend () -> Unit,
    ) {
        if (id in _state.value.busy) return
        _state.update { it.copy(busy = it.busy + id, failures = it.failures - id) }
        try {
            block()
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            fail(id, e)
        } finally {
            _state.update { it.copy(busy = it.busy - id) }
        }
    }

    private fun fail(
        id: String,
        e: ApiError,
    ) = _state.update { it.copy(failures = it.failures + (id to e.toFailure())) }

    private fun noticeOf(
        answer: CalendarSyncAnswer,
        done: CalendarNotice,
    ): CalendarNotice =
        when (answer.status) {
            "busy" -> CalendarNotice.SyncBusy
            "failed" -> CalendarNotice.SyncFailed(answer.link.lastError)
            else -> done
        }

    private fun CalendarLinkOptions.asRequest() = CalendarLinkOptionsRequest(keepDone, onDeleted, importNew)

    companion object {
        const val PREVIEW_STALE = "preview_stale"
    }
}
