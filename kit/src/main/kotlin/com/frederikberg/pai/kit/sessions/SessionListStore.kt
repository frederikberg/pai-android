package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.CloseStatus
import com.frederikberg.pai.contract.ResumeStatus
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.COMPACT_ALREADY_RUNNING
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** When the list renews its row positions. A burst of changes settles after [settleMs] of quiet, a list that never goes quiet after [settleMaxMs]. */
data class SettleTiming(
    val settleMs: Long = 2_500,
    val settleMaxMs: Long = 10_000,
    /** Scrolling counts as using the list for this long after the last movement. */
    val interactionIdleMs: Long = 1_000,
    /** Once the list is free again, the pending settle runs after this pause. */
    val releaseMs: Long = 500,
    /** A sync starts this far before its cursor, to catch a row that committed after the cursor passed its stamp. */
    val syncOverlapMs: Long = 3_000,
    /** A changed first page is written to the cache after this much quiet. */
    val cacheWriteMs: Long = 1_000,
)

sealed interface SessionListPhase {
    data object Loading : SessionListPhase

    data object Ready : SessionListPhase

    data class Failed(
        val message: String,
    ) : SessionListPhase
}

data class SessionListState(
    val phase: SessionListPhase = SessionListPhase.Loading,
    /** Every loaded session that belongs in the list, in their held order ([SessionOrder]). Scope and "hide closed" are applied where rows are built. */
    val rows: List<Session> = emptyList(),
    val scope: SessionListScope = SessionListScope.Manual,
    val hideClosed: Boolean = false,
    /** Sessions the person took out of the list are drawn too; a search finds them either way. */
    val showHidden: Boolean = false,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    /** The last background read failed; the rows shown are what was read before. */
    val refreshError: String? = null,
    /** The part of the list each row is held in, by session id. */
    val places: Map<String, SessionPlace> = emptyMap(),
)

/** A row that changed or went away, for whatever else shows the same session (the search results). */
sealed interface SessionChange {
    data class Replaced(
        val session: Session,
    ) : SessionChange

    data class Removed(
        val id: String,
    ) : SessionChange
}

/** The row at the top of the list screen and how far it is scrolled in; null while the list is at its top. */
data class SessionViewport(
    val sessionId: String,
    val offsetPx: Int,
)

enum class SessionAction { Pin, Hide, ImagesAsText, IdleTimeout, Close, CompactAndClose, Delete, Resume }

/** What an action says back that the person must hear; a success needs no word beyond the row changing. */
sealed interface SessionListEvent {
    /** [message] is the server's own wording when it gave one. */
    data class Failed(
        val action: SessionAction,
        val sessionId: String,
        val message: String,
    ) : SessionListEvent

    /** The compaction runs on the server; the row reads closed when it is done. */
    data class CompactStarted(
        val sessionId: String,
        val alreadyRunning: Boolean,
    ) : SessionListEvent
}

/** A copy of the first page kept for a cold start and for offline. */
interface SessionListCache {
    suspend fun read(): List<Session>?

    suspend fun write(rows: List<Session>)
}

/**
 * The session list: the server's browse list paged in, kept live by incremental syncs that the
 * notification stream asks for, and ordered by a held placement ([SessionOrder]). It is also the one
 * place any screen reads a session from ([SessionDirectory]).
 *
 * A row's content changes the moment the server says so. Its position changes only when the list
 * settles, which it does not while the reader touches it or is scrolled away from the top; the
 * reader's own actions (a pin, a message sent) settle at once.
 */
class SessionListStore(
    private val remote: SessionsRemote,
    private val scope: CoroutineScope,
    private val settings: SessionListSettings = InMemorySessionListSettings(),
    private val cache: SessionListCache? = null,
    private val timing: SettleTiming = SettleTiming(),
    private val clock: () -> Long = System::currentTimeMillis,
) : SessionDirectory {
    private val lock = Any()
    private val order = SessionOrder()
    private val sessions = HashMap<String, Session>()

    /** Sessions seen elsewhere (a search result) that are not rows of the list. */
    private val remembered = HashMap<String, Session>()
    private val flows = HashMap<String, MutableStateFlow<Session?>>()
    private var cursor: String? = null
    private var lastSync: String? = null
    private var started = false
    private var syncing = false
    private var syncAgain = false
    private var firstPageLoaded = false

    private var settleJob: Job? = null
    private var interactionJob: Job? = null
    private var cacheJob: Job? = null
    private var firstUnsettledAt: Long? = null
    private var unsettled = false
    private var interacting = false
    private var touching = false
    private var awayFromTop = false

    private val _state =
        MutableStateFlow(
            SessionListState(
                scope = settings.scope,
                hideClosed = settings.hideClosed,
                showHidden = settings.showHidden,
            ),
        )
    val state: StateFlow<SessionListState> = _state.asStateFlow()

    private val _changes = MutableSharedFlow<SessionChange>(extraBufferCapacity = CHANGE_BUFFER)
    val changes: SharedFlow<SessionChange> = _changes.asSharedFlow()

    private val _events = MutableSharedFlow<SessionListEvent>(extraBufferCapacity = EVENT_BUFFER)
    val events: SharedFlow<SessionListEvent> = _events.asSharedFlow()

    /** Reads the first page and starts listening for changes. Calling it again changes nothing. */
    fun start() {
        synchronized(lock) {
            if (started) return
            started = true
        }
        scope.launch { remote.syncRequests().collect { requestSync() } }
        scope.launch { remote.statusUpdates().collect { applyStatus(it.sessionId, it.status) } }
        scope.launch { loadFirstPage() }
    }

    /** Pull to refresh, or retry after a failed first load. */
    fun refresh() {
        scope.launch { refreshNow() }
    }

    /** [refresh], for a caller that shows a spinner for as long as it takes. */
    suspend fun refreshNow() {
        if (firstPageLoaded) sync() else loadFirstPage()
    }

    /** Where the reader stopped on the list screen, so coming back lands on the same row even if the order settled meanwhile. */
    @Volatile
    var viewport: SessionViewport? = null

    private suspend fun loadFirstPage() {
        val cached = if (firstPageLoaded) null else cache?.read()
        if (!cached.isNullOrEmpty()) {
            synchronized(lock) {
                if (!firstPageLoaded && sessions.isEmpty()) {
                    cached.filter(SessionRows::isListed).forEach { sessions[it.id] = it }
                    order.placeFresh(sessions.values)
                }
            }
            publish { it.copy(phase = SessionListPhase.Ready) }
        } else {
            publish { it.copy(phase = SessionListPhase.Loading) }
        }
        try {
            val page = remote.firstPage(PAGE_SIZE)
            synchronized(lock) {
                val before = sessions.keys.toSet()
                sessions.clear()
                page.sessions.filter(SessionRows::isListed).forEach { sessions[it.id] = it }
                order.placeFresh(sessions.values)
                cursor = page.nextCursor
                lastSync = maxUpdatedAt(page.sessions) ?: Instant.ofEpochMilli(clock()).toString()
                firstPageLoaded = true
                (before - sessions.keys).forEach { _changes.tryEmit(SessionChange.Removed(it)) }
            }
            publish { it.copy(phase = SessionListPhase.Ready, refreshError = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            val kept = synchronized(lock) { sessions.isNotEmpty() }
            publish {
                if (kept) {
                    it.copy(
                        refreshError = e.userMessage,
                    )
                } else {
                    it.copy(phase = SessionListPhase.Failed(e.userMessage))
                }
            }
        }
    }

    fun loadMore() {
        val next =
            synchronized(lock) {
                if (_state.value.loadingMore) return
                cursor ?: return
            }
        publish { it.copy(loadingMore = true) }
        scope.launch {
            try {
                val page = remote.nextPage(next, PAGE_SIZE)
                synchronized(lock) {
                    val appended = page.sessions.filter { SessionRows.isListed(it) && it.id !in sessions }
                    appended.forEach { sessions[it.id] = it }
                    order.place(appended)
                    cursor = page.nextCursor
                }
                publish { it.copy(loadingMore = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                publish { it.copy(loadingMore = false) }
            }
        }
    }

    /** A request that arrives while a sync runs asks for another one behind it: the running one may have been sent before the change. */
    fun requestSync() {
        synchronized(lock) {
            if (!firstPageLoaded) return
            if (syncing) {
                syncAgain = true
                return
            }
            syncing = true
        }
        scope.launch {
            try {
                do {
                    synchronized(lock) { syncAgain = false }
                    sync()
                } while (synchronized(lock) { syncAgain })
            } finally {
                synchronized(lock) { syncing = false }
            }
        }
    }

    private suspend fun sync() {
        val since = synchronized(lock) { lastSync } ?: return
        try {
            var from = overlapped(since)
            var newest = since
            val changed = ArrayList<Session>()
            while (true) {
                val page = remote.changedSince(from, PAGE_SIZE)
                if (page.isEmpty()) break
                changed += page
                val pageMax = maxUpdatedAt(page)
                if (pageMax != null && micros(pageMax) > micros(newest)) newest = pageMax
                // A full page whose rows share one stamp leaves nothing to advance to; the next sync picks up the rest.
                if (page.size < PAGE_SIZE || pageMax == null || micros(pageMax) <= micros(from)) break
                from = pageMax
            }
            merge(changed, newest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            // The cursor has not moved: the next request asks again.
            publish(rebuild = false) { it.copy(refreshError = e.userMessage) }
        }
    }

    private fun merge(
        changed: List<Session>,
        newest: String,
    ) {
        var touched = false
        var reorders = false
        val replaced = ArrayList<Session>()
        val removed = ArrayList<String>()
        synchronized(lock) {
            for (incoming in changed) {
                if (incoming.status.raw == "deleted" || !SessionRows.isListed(incoming)) {
                    if (sessions.remove(incoming.id) != null) touched = true
                    remembered.remove(incoming.id)
                    order.forget(incoming.id)
                    removed += incoming.id
                    continue
                }
                val held = sessions[incoming.id]
                if (held != null && isStale(held, incoming)) continue
                // A row new to this list waits at the bottom for the next settle, so it does not push the rows above it down;
                // a known row keeps its place however its content moved.
                if (held == null) order.placeLast(incoming.id)
                sessions[incoming.id] = incoming
                remembered.remove(incoming.id)
                replaced += incoming
                touched = true
                if (held == null || order.isMisplaced(incoming)) reorders = true
            }
            lastSync = newest
        }
        removed.forEach { _changes.tryEmit(SessionChange.Removed(it)) }
        replaced.forEach { _changes.tryEmit(SessionChange.Replaced(it)) }
        if (reorders) markUnsettled()
        publish(rebuild = touched) { it.copy(refreshError = null) }
    }

    /** A status the open session's stream pushed: its dot, blocker and counts follow at once; its position is not touched. */
    fun applyStatus(
        id: String,
        status: SseStatusEvent,
    ) {
        val updated =
            synchronized(lock) {
                val held = sessions[id] ?: remembered[id] ?: return
                SessionRows.withStatus(held, status).also { store(it) }
            }
        _changes.tryEmit(SessionChange.Replaced(updated))
        publish { it }
    }

    // --- SessionDirectory ---------------------------------------------------------------------

    override fun session(id: String): StateFlow<Session?> =
        synchronized(lock) { flows.getOrPut(id) { MutableStateFlow(sessions[id] ?: remembered[id]) } }.asStateFlow()

    /** The reader sent a message to this session: its row moves to the top at once. */
    override fun noteOwnSend(id: String) {
        val updated =
            synchronized(lock) {
                val held = sessions[id] ?: return
                held.copy(lastActivityAt = Instant.ofEpochMilli(clock()).toString()).also { sessions[id] = it }
            }
        _changes.tryEmit(SessionChange.Replaced(updated))
        settleNow()
    }

    /** Reads the session from the server now; one outside every loaded page is remembered, not added as a row. */
    override suspend fun refresh(id: String) {
        val found =
            try {
                remote.byId(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                null
            } ?: return
        val held = synchronized(lock) { sessions[id] ?: remembered[id] }
        if (held != null && isStale(held, found)) return
        synchronized(lock) { store(found) }
        _changes.tryEmit(SessionChange.Replaced(found))
        publish { it }
    }

    /** Sessions another screen found (a search result) stay readable through [session] without becoming rows. */
    fun remember(found: Collection<Session>) {
        synchronized(lock) {
            found.forEach { if (it.id !in sessions && SessionRows.isListed(it)) remembered[it.id] = it }
            syncFlows()
        }
    }

    // --- Filters ------------------------------------------------------------------------------

    /** The Manual / Scheduled / Both choice; never a request, it re-filters the rows in memory. */
    fun setScope(scope: SessionListScope) {
        settings.scope = scope
        publish(rebuild = false) { it.copy(scope = scope) }
    }

    /** "Hide closed sessions": drops every row with a grey dot. */
    fun setHideClosed(hide: Boolean) {
        settings.hideClosed = hide
        publish(rebuild = false) { it.copy(hideClosed = hide) }
    }

    /** "Show hidden": draws the sessions the person took out of the list; kept on this phone. */
    fun setShowHidden(show: Boolean) {
        settings.showHidden = show
        publish(rebuild = false) { it.copy(showHidden = show) }
    }

    // --- Actions ------------------------------------------------------------------------------

    private fun find(id: String): Session? = synchronized(lock) { sessions[id] ?: remembered[id] }

    /**
     * Flips the pin and reorders the list at once; the server's answer replaces the placeholder, a failure puts
     * the row back. Answers whether the server took it, for a caller that says "Pinned" only once it is true.
     */
    fun togglePinned(id: String): Deferred<Boolean> {
        val held = find(id) ?: return CompletableDeferred(false)
        val pinning = held.pinnedAt == null
        replace(held.copy(pinnedAt = if (pinning) Instant.ofEpochMilli(clock()).toString() else null))
        settleNow()
        return scope.async {
            try {
                adopt(remote.setPinned(id, pinning))
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                replace(held)
                _events.tryEmit(SessionListEvent.Failed(SessionAction.Pin, id, e.userMessage))
                false
            } finally {
                settleNow()
            }
        }
    }

    /**
     * Takes the session out of the list, or puts it back, at once; hiding also unpins it, as the server does. The
     * server's answer replaces the placeholder, a failure puts the row back. Answers whether the server took it.
     */
    fun setHidden(
        id: String,
        hidden: Boolean,
    ): Deferred<Boolean> {
        val held = find(id) ?: return CompletableDeferred(false)
        replace(
            if (hidden) {
                held.copy(hiddenAt = Instant.ofEpochMilli(clock()).toString(), pinnedAt = null)
            } else {
                held.copy(hiddenAt = null)
            },
        )
        settleNow()
        return scope.async {
            try {
                adopt(remote.setHidden(id, hidden))
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                replace(held)
                _events.tryEmit(SessionListEvent.Failed(SessionAction.Hide, id, e.userMessage))
                false
            } finally {
                settleNow()
            }
        }
    }

    /** Whether pictures added to the session's composer go as the text OCR reads from them; the row takes the server's answer. */
    fun setImagesAsText(
        id: String,
        on: Boolean,
    ) {
        scope.launch {
            try {
                adopt(remote.setImagesAsText(id, on))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _events.tryEmit(SessionListEvent.Failed(SessionAction.ImagesAsText, id, e.userMessage))
            }
        }
    }

    /** How long the session may sit idle before the server closes it; the row takes the server's answer. */
    fun setIdleTimeout(
        id: String,
        minutes: Int?,
    ) {
        scope.launch {
            try {
                adopt(remote.setIdleTimeout(id, minutes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _events.tryEmit(SessionListEvent.Failed(SessionAction.IdleTimeout, id, e.userMessage))
            }
        }
    }

    /**
     * Names the session by hand, or hands the name back to the server. [followPhase] unlocks the title and takes the
     * phase's current name at once; otherwise the title is saved (which locks it on the server) and stays locked.
     * Returns null when saved, or the message to show.
     */
    suspend fun saveRename(
        id: String,
        title: String,
        followPhase: Boolean,
    ): String? {
        val trimmed = title.trim()
        return try {
            val held = find(id) ?: return null
            if (followPhase) {
                val phase = held.phaseName
                if (phase != null && phase != held.title) adopt(remote.rename(id, phase))
                adopt(remote.setTitleLocked(id, false))
            } else {
                if (trimmed.isEmpty()) return null
                val renamed = remote.rename(id, trimmed).also(::adopt)
                if (!renamed.titleLocked) adopt(remote.setTitleLocked(id, true))
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            e.userMessage
        }
    }

    /**
     * Stops the session's process. The answer takes seconds (the agent kills the process), so nothing waits on it;
     * the row reads closed only once the server confirms, and a failure is an event, never a closed-looking row.
     * The answer says whether it closed, for a caller that offers to open it again.
     */
    fun close(id: String): Deferred<Boolean> =
        scope.async {
            try {
                val result = remote.close(id)
                when (result.status) {
                    CloseStatus.Closed, CloseStatus.AlreadyClosed -> {
                        find(id)?.let { replace(SessionRows.closed(it)) }
                        true
                    }
                    else -> {
                        _events.tryEmit(SessionListEvent.Failed(SessionAction.Close, id, result.detail ?: CLOSE_FAILED))
                        false
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _events.tryEmit(SessionListEvent.Failed(SessionAction.Close, id, e.userMessage))
                false
            }
        }

    /** Asks the server to compact the conversation and then close it; the row reads closed when the status stream says so. */
    fun compactAndClose(id: String) {
        scope.launch {
            try {
                val status = remote.compactAndClose(id)
                _events.tryEmit(SessionListEvent.CompactStarted(id, status == COMPACT_ALREADY_RUNNING))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _events.tryEmit(SessionListEvent.Failed(SessionAction.CompactAndClose, id, e.userMessage))
            }
        }
    }

    /** Turns a closed (or never driven) session into a running one; the server answers with the row as it stands once launched. */
    fun resume(id: String) {
        scope.launch {
            try {
                val result = remote.resume(id)
                if (result.status == ResumeStatus.Refused) {
                    _events.tryEmit(SessionListEvent.Failed(SessionAction.Resume, id, result.detail ?: RESUME_REFUSED))
                } else {
                    result.session?.takeIf { it.id == id }?.let(::adopt)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _events.tryEmit(SessionListEvent.Failed(SessionAction.Resume, id, e.userMessage))
            }
        }
    }

    /**
     * Removes the row at once and sends the delete. There is no hold and no undo: the delete cannot be taken back, and an
     * undo that only worked because it had not happened yet would be worse than none. A delete that never reached the
     * server puts the row back, since the session still exists there.
     */
    fun delete(id: String) {
        val held = find(id) ?: return
        remove(id)
        scope.launch {
            try {
                remote.delete(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                synchronized(lock) {
                    sessions[id] = held
                    order.place(listOf(held))
                }
                _changes.tryEmit(SessionChange.Replaced(held))
                publish { it }
                _events.tryEmit(SessionListEvent.Failed(SessionAction.Delete, id, e.userMessage))
            }
        }
    }

    // --- Rows ---------------------------------------------------------------------------------

    /** Writes the row wherever the list holds it, and tells the other readers. */
    private fun replace(session: Session) {
        synchronized(lock) { store(session) }
        _changes.tryEmit(SessionChange.Replaced(session))
        publish { it }
    }

    /** A single-session answer carries no project or phase name; the row keeps the ones the list read. */
    private fun adopt(answer: Session) = replace(SessionRows.answeredOver(find(answer.id), answer))

    private fun remove(id: String) {
        synchronized(lock) {
            sessions.remove(id)
            remembered.remove(id)
            order.forget(id)
        }
        _changes.tryEmit(SessionChange.Removed(id))
        publish { it }
    }

    /** Caller holds the lock. A row of the list stays a row; any other stays remembered. */
    private fun store(session: Session) {
        if (session.id in sessions) sessions[session.id] = session else remembered[session.id] = session
        syncFlows()
    }

    private fun syncFlows() {
        flows.forEach { (id, flow) -> flow.value = sessions[id] ?: remembered[id] }
    }

    // --- When positions are renewed -----------------------------------------------------------

    private fun held() = interacting || touching || awayFromTop

    private fun markUnsettled() {
        synchronized(lock) {
            val now = clock()
            val first = firstUnsettledAt ?: now.also { firstUnsettledAt = it }
            unsettled = true
            schedule(maxOf(0L, minOf(timing.settleMs, first + timing.settleMaxMs - now)))
        }
    }

    private fun schedule(delayMs: Long) {
        settleJob?.cancel()
        settleJob =
            scope.launch {
                delay(delayMs)
                if (synchronized(lock) { !held() }) settleNow()
            }
    }

    /** The reader acted: every placement is renewed now, pending changes included. */
    fun settleNow() {
        synchronized(lock) {
            settleJob?.cancel()
            settleJob = null
            unsettled = false
            firstUnsettledAt = null
            order.place(sessions.values)
        }
        publish { it }
    }

    private fun release() {
        synchronized(lock) { if (unsettled && !held()) schedule(timing.releaseMs) }
    }

    /** A finger is on the list; the order is held for as long as it stays there. */
    fun setTouching(down: Boolean) {
        synchronized(lock) { touching = down }
        if (!down) release()
    }

    /** The list is moving under the reader: the order is held until it has been still a moment. */
    fun noteInteraction() {
        synchronized(lock) {
            interacting = true
            interactionJob?.cancel()
            interactionJob =
                scope.launch {
                    delay(timing.interactionIdleMs)
                    synchronized(lock) { interacting = false }
                    release()
                }
        }
    }

    /** Whether the list is scrolled away from its top; the rows in view stay where they are until it returns. */
    fun setAwayFromTop(away: Boolean) {
        synchronized(lock) {
            if (awayFromTop == away) return
            awayFromTop = away
        }
        if (!away) release()
    }

    /** The list left the screen: nothing is being looked at, so nothing is held. */
    fun releaseHold() {
        synchronized(lock) {
            interactionJob?.cancel()
            interactionJob = null
            interacting = false
            touching = false
            awayFromTop = false
        }
        release()
    }

    private fun publish(
        rebuild: Boolean = true,
        change: (SessionListState) -> SessionListState,
    ) {
        synchronized(lock) {
            val changed = change(_state.value)
            _state.value =
                if (rebuild) {
                    ordered().let { rows ->
                        changed.copy(
                            rows = rows,
                            places = rows.associate { it.id to order.placeOf(it) },
                            hasMore = cursor != null,
                        )
                    }
                } else {
                    changed
                }
            syncFlows()
            if (rebuild) scheduleCacheWrite()
        }
    }

    private fun ordered(): List<Session> = sessions.values.sortedWith(order.comparator)

    private fun scheduleCacheWrite() {
        val target = cache ?: return
        if (!firstPageLoaded || cacheJob?.isActive == true) return
        cacheJob =
            scope.launch {
                delay(timing.cacheWriteMs)
                val rows = synchronized(lock) { ordered().take(PAGE_SIZE) }
                try {
                    target.write(rows)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: java.io.IOException) {
                    // A cache that cannot be written costs only the next cold start.
                }
            }
    }

    private fun maxUpdatedAt(rows: List<Session>): String? = rows.mapNotNull { it.updatedAt }.maxByOrNull(::micros)

    /** Whether [incoming] is a version of [held] no newer than the one already held: an answer that was in flight when something newer landed. */
    private fun isStale(
        held: Session,
        incoming: Session,
    ): Boolean {
        val a = held.updatedAt ?: return false
        val b = incoming.updatedAt ?: return false
        return micros(b) <= micros(a)
    }

    private fun overlapped(cursor: String): String =
        try {
            OffsetDateTime
                .parse(cursor)
                .toInstant()
                .minusMillis(timing.syncOverlapMs)
                .toString()
        } catch (_: DateTimeParseException) {
            cursor
        }

    /** Microsecond precision of a server timestamp; the stamps differ below the millisecond. */
    private fun micros(iso: String): Long =
        try {
            val at = OffsetDateTime.parse(iso).toInstant()
            at.epochSecond * MICROS_PER_SECOND + at.nano / NANOS_PER_MICRO
        } catch (_: DateTimeParseException) {
            0L
        }

    companion object {
        const val PAGE_SIZE = 100
        private const val CHANGE_BUFFER = 64
        private const val EVENT_BUFFER = 16
        private const val MICROS_PER_SECOND = 1_000_000L
        private const val NANOS_PER_MICRO = 1_000
        private const val CLOSE_FAILED = "Could not close the session"
        private const val RESUME_REFUSED = "Could not resume the session"
    }
}
