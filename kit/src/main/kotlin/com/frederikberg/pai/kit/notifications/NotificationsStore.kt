package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationsResponse
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.api.ReadTarget
import com.frederikberg.pai.kit.api.getNotification
import com.frederikberg.pai.kit.api.getNotificationSummary
import com.frederikberg.pai.kit.api.listNotifications
import com.frederikberg.pai.kit.api.markNotificationsRead
import com.frederikberg.pai.kit.api.markNotificationsUnread
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.io.IOException

/** The feed as a screen draws it. */
sealed interface NotificationsState {
    data object Loading : NotificationsState

    data class Failed(
        val message: String,
    ) : NotificationsState

    /**
     * [rows] newest first; [hasMore] says older rows exist; [loadingMore] a page of them is on its way;
     * [fromCache] the rows are the copy kept from an earlier read, shown until the server answers.
     */
    data class Loaded(
        val rows: List<PaiNotification>,
        val hasMore: Boolean,
        val loadingMore: Boolean = false,
        val fromCache: Boolean = false,
    ) : NotificationsState
}

/**
 * The notification feed and the unread count: a first page, older pages on demand, an unread-only
 * view, and the account stream folded in.
 *
 * The count is the server's (every answer and every stream event carries it), so the badge and the
 * feed never disagree. Marking read or unread changes the row at once and puts it back if the server
 * refuses; a row marked read stays in an unread-only view until the next load, so nothing moves under
 * a thumb. A read made elsewhere changes the count at once and the rows at the next load.
 */
class NotificationsStore(
    private val api: ApiClient,
    /** Where the first page of the whole feed is kept for a cold start and for offline. */
    private val cache: DiskStore,
    unreadOnly: Boolean = false,
    private val pageSize: Int = PAGE_SIZE,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val _unreadOnly = MutableStateFlow(unreadOnly)
    val unreadOnly: StateFlow<Boolean> = _unreadOnly.asStateFlow()

    private val cached: NotificationsResponse? = cache.read(FEED, NotificationsResponse.serializer())

    private val _state =
        MutableStateFlow<NotificationsState>(
            cached?.takeUnless { unreadOnly }?.let { NotificationsState.Loaded(it.notifications, it.hasMore, fromCache = true) }
                ?: NotificationsState.Loading,
        )
    val state: StateFlow<NotificationsState> = _state.asStateFlow()

    private val _unread = MutableStateFlow(cached?.unread ?: 0)

    /** How many notifications are unread across the whole feed, whichever rows are loaded. */
    val unread: StateFlow<Int> = _unread.asStateFlow()

    /** What the last action that failed said, in words; null when there is nothing to say. */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /** Set once the feed was opened: from then on a reconnect reads the rows again, not only the count. */
    @Volatile
    private var rowsWanted = false

    fun clearNotice() {
        _notice.value = null
    }

    /**
     * Keeps the count and the feed current for as long as [scope] lives: reads the count now, folds in
     * every [events] record, and reads again on every [heal] (a reconnect, a return to the front).
     */
    fun start(
        scope: CoroutineScope,
        events: Flow<NotificationEvent>,
        heal: Flow<Unit>,
    ) {
        scope.launch { events.collect { onEvent(it) } }
        scope.launch {
            refreshSummary()
            heal.collect {
                if (rowsWanted) reload(loadedCount()) else refreshSummary()
            }
        }
    }

    /** Reads the first page again under the current view. Rows already shown stay if the read fails. */
    suspend fun load() {
        rowsWanted = true
        reload(pageSize)
    }

    suspend fun setUnreadOnly(only: Boolean) {
        if (_unreadOnly.value == only) return
        _unreadOnly.value = only
        // A different view is a different list, which starts from its own first page.
        _state.value = NotificationsState.Loading
        reload(pageSize)
    }

    /** Appends the next older page; ignored while one is under way, when there is none, or over a cached copy. */
    suspend fun loadMore() {
        val current = _state.value as? NotificationsState.Loaded ?: return
        if (!current.hasMore || current.loadingMore || current.fromCache || current.rows.isEmpty()) return
        _state.value = current.copy(loadingMore = true)
        try {
            val page = api.listNotifications(pageSize, current.rows.last().id, unreadOnly = _unreadOnly.value)
            _unread.value = page.unread
            _state.update { state ->
                val loaded = state as? NotificationsState.Loaded ?: return@update state
                val known = loaded.rows.mapTo(HashSet()) { it.id }
                loaded.copy(
                    rows = loaded.rows + page.notifications.filter { it.id !in known },
                    hasMore = page.hasMore,
                    loadingMore = false,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _notice.value = e.userMessage
            _state.update { (it as? NotificationsState.Loaded)?.copy(loadingMore = false) ?: it }
        }
    }

    /** Marks one row read: the swipe of a thumb, and what opening it does first. */
    suspend fun markRead(id: String) = mark(id, read = true)

    /** Marks one read row unread again, so it is waiting when the person comes back to it. */
    suspend fun markUnread(id: String) = mark(id, read = false)

    /** Marks every unread row of the feed read, rows beyond the loaded ones included. */
    suspend fun markAllRead() {
        val before = _state.value
        val unreadBefore = _unread.value
        val now = clock.instant().toString()
        _state.update { state -> state.mapRows { if (it.isUnread) it.copy(readAt = now) else it } }
        _unread.value = 0
        try {
            api.markNotificationsRead(ReadTarget.All)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = before
            _unread.value = unreadBefore
            _notice.value = e.userMessage
        }
    }

    /**
     * Where opening [id] should land in its session's transcript: the message it was raised from. The
     * server resolves that link lazily, so a row loaded before the message existed is read again.
     */
    suspend fun anchorOf(id: String): Long? {
        loadedRow(id)?.anchor?.let { return it.messageId }
        return fetch(id)?.anchor?.messageId
    }

    /**
     * The notification [id], read from the server and put at the top of the feed when it is not loaded:
     * a tapped push may name a row far older than the first page. Null when it is gone.
     */
    suspend fun reveal(id: String): PaiNotification? {
        val row = loadedRow(id) ?: fetch(id) ?: return null
        _state.update { state ->
            val loaded = state as? NotificationsState.Loaded ?: return@update state
            if (loaded.rows.any { it.id == id }) loaded else loaded.copy(rows = listOf(row) + loaded.rows)
        }
        return row
    }

    /** Folds one record of the account stream in. */
    fun onEvent(event: NotificationEvent) {
        when (event) {
            is NotificationEvent.Notification -> {
                _unread.value = event.event.unread
                val row = event.event.notification
                _state.update { state ->
                    val loaded = state as? NotificationsState.Loaded ?: return@update state
                    // A cached copy may be missing rows between itself and this one: the next read closes that gap.
                    val skip =
                        loaded.fromCache ||
                            loaded.rows.any { it.id == row.id } ||
                            (_unreadOnly.value && !row.isUnread)
                    if (skip) state else loaded.copy(rows = listOf(row) + loaded.rows)
                }
            }
            is NotificationEvent.Read -> _unread.value = event.unread
            else -> Unit
        }
    }

    /** The cheap read of the count alone, for the badge while the feed is closed. */
    suspend fun refreshSummary() {
        try {
            _unread.value = api.getNotificationSummary().unread
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            // The count already shown stays; the next reconnect asks again.
        }
    }

    private fun loadedCount(): Int =
        (_state.value as? NotificationsState.Loaded)
            ?.takeUnless { it.fromCache }
            ?.rows
            ?.size
            ?.coerceIn(pageSize, MAX_RELOAD) ?: pageSize

    private fun loadedRow(id: String): PaiNotification? =
        (_state.value as? NotificationsState.Loaded)?.rows?.firstOrNull { it.id == id }

    private suspend fun fetch(id: String): PaiNotification? =
        try {
            api.getNotification(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            null
        }

    private suspend fun reload(limit: Int) {
        val only = _unreadOnly.value
        try {
            val page = api.listNotifications(limit, unreadOnly = only)
            // The view may have changed while the page was on its way; that view's own read wins.
            if (_unreadOnly.value != only) return
            _unread.value = page.unread
            _state.value = NotificationsState.Loaded(page.notifications, page.hasMore)
            if (!only) keep(page)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            // A feed already on screen stays; only a first load has nothing to fall back to.
            if (_state.value is NotificationsState.Loaded) {
                _notice.value = e.userMessage
            } else {
                _state.value = NotificationsState.Failed(e.userMessage)
            }
        }
    }

    private suspend fun mark(
        id: String,
        read: Boolean,
    ) {
        val row = loadedRow(id)
        if (row != null && row.isUnread != read) return
        val readAt = if (read) clock.instant().toString() else null
        _state.update { state -> state.mapRows { if (it.id == id) it.copy(readAt = readAt) else it } }
        if (row != null) _unread.update { (it + if (read) -1 else 1).coerceAtLeast(0) }
        try {
            if (read) api.markNotificationsRead(ReadTarget.Ids(listOf(id))) else api.markNotificationsUnread(listOf(id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (row != null) {
                _state.update { state -> state.mapRows { if (it.id == id) row else it } }
                _unread.update { (it + if (read) 1 else -1).coerceAtLeast(0) }
            }
            _notice.value = e.userMessage
        }
    }

    private fun keep(page: NotificationsResponse) {
        val first = page.notifications.take(pageSize)
        val copy = page.copy(notifications = first, hasMore = page.hasMore || page.notifications.size > first.size)
        try {
            cache.write(FEED, NotificationsResponse.serializer(), copy)
        } catch (_: IOException) {
            // A copy that could not be written is only a slower cold start.
        }
    }

    companion object {
        const val PAGE_SIZE = 50
        private const val MAX_RELOAD = 200
        private const val FEED = "feed"

        private fun NotificationsState.mapRows(transform: (PaiNotification) -> PaiNotification): NotificationsState =
            if (this is NotificationsState.Loaded) copy(rows = rows.map(transform)) else this
    }
}
