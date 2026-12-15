package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.contract.UnreadByChannel
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

/** What the screen draws: the rows under the filter, the chips' kinds and every unread count. */
data class NotificationsState(
    /** Newest first. */
    val rows: List<PaiNotification> = emptyList(),
    /** False until a read for the current filter answered, so an empty list is not mistaken for a loading one. */
    val loaded: Boolean = false,
    val loadError: String? = null,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    /** The kinds with rows in the inbox, in the server's order and words: what the chips are drawn from. */
    val feedKinds: List<NotificationKindInfo> = emptyList(),
    /** What the list applies now: the remembered choice, with a kind this person is not served read as All. */
    val filter: NotificationFilter = NotificationFilter(),
    /** Whether the Sessions sub-choice (scheduled runs or not) is on offer: the owner's, under Sessions only. */
    val offersSourceChoice: Boolean = false,
    /** Unread rows of the whole inbox, whichever kind shows. */
    val unread: Int = 0,
    val unreadByChannel: UnreadByChannel = emptyMap(),
) {
    /** Unread rows the showing kind holds; all of them under All. */
    val shownUnread: Int get() =
        if (filter.kindId ==
            NotificationFilter.ALL
        ) {
            unread
        } else {
            unreadByChannel[filter.kindId] ?: 0
        }

    /** Unread rows the showing kind hides: what the hint line names. */
    val hiddenUnread: Int get() = (unread - shownUnread).coerceAtLeast(0)

    /** The label of the showing kind, null under All. */
    val kindLabel: String? get() = feedKinds.firstOrNull { it.id == filter.kindId }?.label

    /** Everything that makes this a different list: a new one starts at its top. */
    val identity: String get() = "${filter.kindId}|${filter.source.wire}|${filter.unreadOnly}"
}

/** What a mark-read changed: [ids] are the rows, which an undo names; empty when the server did not say. */
data class ReadChange(
    val marked: Int,
    val ids: List<String>,
)

/**
 * The notification feed of one sign-in: the rows under the person's filter, their counts per kind, and
 * the account stream folded in.
 *
 * The counts are the server's (every answer and every stream event carries them), so the bell, the chips
 * and the list never disagree. Marking read or unread changes the row at once and puts it back if the
 * server refuses; a row marked read stays in an unread-only view until the next load, so nothing moves
 * under a thumb. While the screen is open ([setAttached]) a live arrival that matches the filter goes to
 * the top, and a read made elsewhere is taken over by the rows already loaded, none removed.
 */
class NotificationsStore(
    private val remote: NotificationsRemote,
    private val scope: CoroutineScope,
    private val memory: FilterMemory = InMemoryFilterMemory(),
    private val pageSize: Int = PAGE_SIZE,
    private val clock: Clock = Clock.systemUTC(),
) {
    private var storedKind = memory.kindId
    private var source = memory.source
    private var unreadOnly = memory.unreadOnly
    private var feedKinds: List<NotificationKindInfo> = emptyList()
    private var kindsKnown = false
    private var hasScheduledSource = false
    private val attachedFlow = MutableStateFlow(false)
    private val attached get() = attachedFlow.value

    /** Reads are numbered as they start; only the newest one applies. */
    private var loadSequence = 0
    private var refreshing = false
    private var refreshQueued = false

    private val mutableState = MutableStateFlow(NotificationsState(filter = effectiveFilter()))
    val state: StateFlow<NotificationsState> = mutableState.asStateFlow()

    /** How many rows of the whole inbox are unread: the bell's number. */
    val unread: StateFlow<Int> =
        state.map { it.unread }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, 0)

    /** What the last action that failed said, in words; null when there is nothing to say. */
    private val mutableNotice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = mutableNotice.asStateFlow()

    fun clearNotice() {
        mutableNotice.value = null
    }

    /**
     * Runs [block] in the store's own scope: a write started from a screen that is left a moment later still
     * finishes.
     */
    fun launch(block: suspend NotificationsStore.() -> Unit) {
        scope.launch { block() }
    }

    /** [launch] for a write whose answer the screen waits for. */
    fun <T> async(block: suspend NotificationsStore.() -> T): Deferred<T> = scope.async { block() }

    /** Keeps the counts and the open list current for as long as the store's scope lives. */
    fun start(
        events: Flow<NotificationEvent>,
        heal: Flow<Unit>,
    ) {
        scope.launch { events.collect(::onEvent) }
        scope.launch {
            refreshSummary()
            heal.collect {
                refreshKinds()
                if (attached && state.value.loaded) refreshLoadedRows() else refreshSummary()
            }
        }
    }

    /** Whether the screen is on screen: arrivals and read changes touch the loaded rows only then. */
    val isOpen: StateFlow<Boolean> = attachedFlow.asStateFlow()

    fun setAttached(on: Boolean) {
        attachedFlow.value = on
    }

    // The filter

    /** The remembered choice as the list applies it. */
    private fun effectiveFilter(): NotificationFilter {
        val kind =
            if (storedKind == NotificationFilter.ALL ||
                feedKinds.any { it.id == storedKind }
            ) {
                storedKind
            } else {
                NotificationFilter.ALL
            }
        val offered = hasScheduledSource && kind == NotificationFilter.SESSIONS
        return NotificationFilter(kind, if (offered) source else SourceChoice.Any, unreadOnly)
    }

    private fun publishFilter() {
        val filter = effectiveFilter()
        mutableState.update {
            it.copy(
                filter = filter,
                feedKinds = feedKinds,
                offersSourceChoice = hasScheduledSource && filter.kindId == NotificationFilter.SESSIONS,
            )
        }
    }

    /** Puts the filter in effect and, when it names another list than the one loaded, reads that list. */
    private suspend fun filterChanged() {
        val before = state.value
        publishFilter()
        if (state.value.identity == before.identity) return
        mutableState.update {
            it.copy(rows = emptyList(), loaded = false, hasMore = false, loadError = null, loadingMore = false)
        }
        if (before.loaded || before.loadError != null) reload()
    }

    suspend fun setKind(kindId: String) {
        if (kindId == state.value.filter.kindId) return
        storedKind = kindId
        memory.kindId = kindId
        filterChanged()
    }

    suspend fun setSource(choice: SourceChoice) {
        if (choice == source) return
        source = choice
        memory.source = choice
        filterChanged()
    }

    suspend fun setUnreadOnly(only: Boolean) {
        if (only == unreadOnly) return
        unreadOnly = only
        memory.unreadOnly = only
        filterChanged()
    }

    /** Whether this person has scheduled runs to tell apart (the owner): the Sessions sub-choice is theirs alone. */
    suspend fun setScheduledSource(has: Boolean) {
        if (has == hasScheduledSource) return
        hasScheduledSource = has
        filterChanged()
    }

    /** Reads the kinds the person has again: a chip for each that has rows in the inbox. */
    suspend fun refreshKinds() {
        val kinds =
            try {
                remote.kinds()
            } catch (e: CancellationException) {
                throw e
            } catch (_: ApiError) {
                return
            }
        feedKinds = kinds.filter { it.inFeed }
        kindsKnown = true
        filterChanged()
    }

    // Loading

    /** The first page, unless a list is loaded already: re-entering the screen must not discard a reader's place. */
    suspend fun ensureLoaded() {
        if (state.value.loaded) return
        // The kinds decide which list a remembered kind names, so they come first.
        if (!kindsKnown) refreshKinds()
        if (!state.value.loaded) reload()
    }

    /** Reads the first page under the filter, replacing what is held. */
    suspend fun reload() {
        val sequence = ++loadSequence
        val filter = state.value.filter
        mutableState.update { it.copy(loadError = null) }
        try {
            val page = remote.list(pageSize, null, channelOf(filter), filter.source.scheduled, filter.unreadOnly)
            if (sequence != loadSequence) return
            mutableState.update {
                it.copy(
                    rows = page.notifications,
                    loaded = true,
                    hasMore = page.hasMore,
                    loadingMore = false,
                    loadError = null,
                    unread = page.unread,
                    unreadByChannel = page.unreadByChannel ?: it.unreadByChannel,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (sequence != loadSequence) return
            // A list already on screen stays; only a first load has nothing to fall back to.
            if (state.value.loaded) {
                mutableNotice.value = e.userMessage
            } else {
                mutableState.update {
                    it.copy(loadError = e.userMessage)
                }
            }
        }
    }

    /** Appends the next older page; ignored while one is under way or when there is none. */
    suspend fun loadMore() {
        val current = state.value
        val last = current.rows.lastOrNull() ?: return
        if (!current.loaded || !current.hasMore || current.loadingMore) return
        val sequence = loadSequence
        val filter = current.filter
        mutableState.update { it.copy(loadingMore = true) }
        try {
            val page = remote.list(pageSize, last.id, channelOf(filter), filter.source.scheduled, filter.unreadOnly)
            if (sequence != loadSequence) return
            mutableState.update { state ->
                val known = state.rows.mapTo(HashSet()) { it.id }
                state.copy(
                    rows = state.rows + page.notifications.filter { it.id !in known },
                    hasMore = page.hasMore,
                    loadingMore = false,
                    unread = page.unread,
                    unreadByChannel = page.unreadByChannel ?: state.unreadByChannel,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (sequence == loadSequence) {
                mutableNotice.value = e.userMessage
                mutableState.update { it.copy(loadingMore = false) }
            }
        }
    }

    /** The cheap read of the counts alone, for the bell while the list is closed. */
    suspend fun refreshSummary() {
        try {
            val summary = remote.summary()
            applyCounts(summary.unread, summary.unreadByChannel)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            // The count already shown stays; the next reconnect asks again.
        }
    }

    private fun applyCounts(
        unread: Int,
        byChannel: UnreadByChannel?,
    ) {
        mutableState.update { it.copy(unread = unread, unreadByChannel = byChannel ?: it.unreadByChannel) }
    }

    private fun adjustUnread(
        channel: String?,
        by: Int,
    ) {
        mutableState.update { state ->
            state.copy(
                unread = (state.unread + by).coerceAtLeast(0),
                unreadByChannel =
                    if (channel != null && channel in state.unreadByChannel) {
                        state.unreadByChannel +
                            (channel to ((state.unreadByChannel[channel] ?: 0) + by).coerceAtLeast(0))
                    } else {
                        state.unreadByChannel
                    },
            )
        }
    }

    // Staying true while open

    private fun channelOf(row: PaiNotification): String? = row.channelIn(feedKinds)

    private fun channelOf(filter: NotificationFilter): String? =
        filter.kindId.takeUnless {
            it == NotificationFilter.ALL
        }

    private fun inScope(
        row: PaiNotification,
        filter: NotificationFilter,
    ): Boolean {
        if (filter.kindId != NotificationFilter.ALL && channelOf(row) != filter.kindId) return false
        return when (filter.source) {
            SourceChoice.Any -> true
            SourceChoice.Scheduled -> row.taskName != null
            SourceChoice.NotScheduled -> row.taskName == null
        }
    }

    /** Whether [row] belongs in the list as filtered. */
    private fun matches(row: PaiNotification): Boolean {
        val filter = state.value.filter
        return inScope(row, filter) && !(filter.unreadOnly && !row.isUnread)
    }

    /** Puts a row that arrived live at the top when the filter would show it and it is not there already. */
    fun insertArrival(row: PaiNotification) {
        mutableState.update { state ->
            if (!attached || !state.loaded || state.rows.any { it.id == row.id } || !matches(row)) {
                state
            } else {
                state.copy(rows = listOf(row) + state.rows)
            }
        }
    }

    /**
     * Reads the loaded rows again after a read change elsewhere, or on coming back to the screen: takes
     * over their read state and alert state without removing any row, puts rows that arrived meanwhile at
     * the top, and takes the counts. One request for the loaded window (at most [MAX_WINDOW] rows) under
     * the filter's kind and source, whatever its Unread choice, since a row read elsewhere would be missing
     * from an unread-only answer and could not be told from one that is simply not in the window.
     */
    suspend fun refreshLoadedRows() {
        if (!attached || !state.value.loaded) return
        if (refreshing) {
            refreshQueued = true
            return
        }
        refreshing = true
        try {
            do {
                refreshQueued = false
                refreshLoadedRowsOnce()
            } while (refreshQueued)
        } finally {
            refreshing = false
        }
    }

    private suspend fun refreshLoadedRowsOnce() {
        val sequence = loadSequence
        val filter = state.value.filter
        val window =
            state.value.rows.size
                .coerceIn(pageSize, MAX_WINDOW)
        val page =
            try {
                remote.list(window, null, channelOf(filter), filter.source.scheduled, false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: ApiError) {
                return
            }
        if (sequence != loadSequence) return
        mutableState.update { state ->
            val fetched = page.notifications
            val loadedIds = state.rows.mapTo(HashSet()) { it.id }
            val fresh = fetched.takeWhile { it.id !in loadedIds }
            val counted =
                state.copy(
                    unread = page.unread,
                    unreadByChannel =
                        page.unreadByChannel ?: state.unreadByChannel,
                )
            if (state.rows.isNotEmpty() && fetched.isNotEmpty() && fresh.size == fetched.size) {
                // The window holds none of what was loaded: more arrived than it covers, so a gap would
                // sit between the new rows and the old.
                counted.copy(rows = fetched.filter { !filter.unreadOnly || it.isUnread }, hasMore = page.hasMore)
            } else {
                val byId = fetched.associateBy { it.id }
                val merged =
                    state.rows.map { row ->
                        byId[row.id]?.let { row.copy(readAt = it.readAt, alert = it.alert) }
                            ?: row
                    }
                val arrived = fresh.filter { !filter.unreadOnly || it.isUnread }
                counted.copy(rows = arrived + merged)
            }
        }
    }

    private fun onEvent(event: NotificationEvent) {
        when (event) {
            is NotificationEvent.Notification -> {
                applyCounts(event.event.unread, event.event.unreadByChannel)
                insertArrival(event.event.notification)
            }
            is NotificationEvent.Read -> {
                applyCounts(event.unread, event.unreadByChannel)
                scope.launch { refreshLoadedRows() }
            }
            else -> Unit
        }
    }

    // Reading and unreading

    private fun withRead(
        id: String,
        readAt: String?,
    ) = mutableState.update { state ->
        state.copy(rows = state.rows.map { if (it.id == id) it.copy(readAt = readAt) else it })
    }

    private fun loadedRow(id: String): PaiNotification? = state.value.rows.firstOrNull { it.id == id }

    /** Marks one row read: a swipe, and what opening it does first. */
    suspend fun markRead(id: String) = mark(id, read = true)

    /** Marks one read row unread again, so it is waiting when the person comes back to it. */
    suspend fun markUnread(id: String) = mark(id, read = false)

    private suspend fun mark(
        id: String,
        read: Boolean,
    ) {
        val row = loadedRow(id)
        if (row != null && row.isUnread != read) return
        if (row != null) {
            withRead(id, if (read) clock.instant().toString() else null)
            adjustUnread(channelOf(row), if (read) -1 else 1)
        }
        try {
            if (read) remote.markRead(listOf(id)) else remote.markUnread(listOf(id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (row != null) {
                withRead(id, row.readAt)
                adjustUnread(channelOf(row), if (read) 1 else -1)
            }
            mutableNotice.value = e.userMessage
        }
    }

    /**
     * Marks every unread row the showing kind and its sub-choice cover read, loaded or not, so marking
     * alerts read never sweeps away unread session messages. Answers what the server changed, or null
     * when it refused and nothing changed.
     */
    suspend fun markShownRead(): ReadChange? {
        val filter = state.value.filter
        if (state.value.shownUnread <= 0) return ReadChange(0, emptyList())
        val answer =
            try {
                remote.markAllRead(channelOf(filter), filter.source.scheduled)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                mutableNotice.value = e.userMessage
                return null
            }
        val changed = answer.ids.orEmpty().toSet()
        val now = clock.instant().toString()
        mutableState.update { state ->
            // An answer without ids names no row: take the loaded rows the filter covers, which are the ones it read.
            val rows =
                state.rows.map {
                    if (it.isUnread &&
                        (it.id in changed || (answer.ids == null && inScope(it, filter)))
                    ) {
                        it.copy(readAt = now)
                    } else {
                        it
                    }
                }
            val byChannel =
                if (filter.kindId == NotificationFilter.ALL) {
                    state.unreadByChannel.mapValues { 0 }
                } else {
                    state.unreadByChannel +
                        (
                            filter.kindId to
                                ((state.unreadByChannel[filter.kindId] ?: 0) - answer.marked).coerceAtLeast(
                                    0,
                                )
                        )
                }
            state.copy(
                rows = rows,
                unread = (state.unread - answer.marked).coerceAtLeast(0),
                unreadByChannel = byChannel,
            )
        }
        return ReadChange(answer.marked, answer.ids.orEmpty())
    }

    /** Turns the rows [markShownRead] changed unread again; the counts are read from the server, which knows the kinds of the rows not loaded. Answers whether it took. */
    suspend fun undoMarkRead(ids: List<String>): Boolean {
        if (ids.isEmpty()) return false
        try {
            remote.markUnread(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            mutableNotice.value = e.userMessage
            return false
        }
        val undone = ids.toSet()
        mutableState.update { state ->
            state.copy(rows = state.rows.map { if (it.id in undone && !it.isUnread) it.copy(readAt = null) else it })
        }
        refreshSummary()
        return true
    }

    // Single rows

    /**
     * Where opening [id] should land in its session's transcript: the message it was raised from. The
     * server resolves that link lazily, so a row loaded before the message existed is read again.
     */
    suspend fun anchorOf(id: String): Long? {
        loadedRow(id)?.anchor?.let { return it.messageId }
        return fetch(id)?.anchor?.messageId
    }

    /**
     * The notification [id], read from the server and put at the top of the list when it is not loaded: a
     * tapped link may name a row far older than the first page. Null when it is gone.
     */
    suspend fun reveal(id: String): PaiNotification? {
        val row = loadedRow(id) ?: fetch(id) ?: return null
        mutableState.update { state ->
            if (!state.loaded || state.rows.any { it.id == id }) state else state.copy(rows = listOf(row) + state.rows)
        }
        return row
    }

    private suspend fun fetch(id: String): PaiNotification? =
        try {
            remote.get(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            null
        }

    companion object {
        const val PAGE_SIZE = 50
        private const val MAX_WINDOW = 200
    }
}
