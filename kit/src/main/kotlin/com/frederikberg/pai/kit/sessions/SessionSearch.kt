package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.api.SessionSearchMode
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** A window over a session's last activity, as the server takes it. */
class TimeBounds(
    val since: Instant?,
    val until: Instant?,
) {
    val sinceWire: String? get() = since?.let(::wire)
    val untilWire: String? get() = until?.let(::wire)

    private fun wire(at: Instant): String = WIRE.format(at.atOffset(ZoneOffset.UTC))

    private companion object {
        val WIRE: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'+00:00'")
    }
}

/** The time window of a search: a few named ones, or two days the person picked. */
sealed interface TimeWindow {
    enum class Preset { Today, SinceYesterday, Last7Days, Last30Days }

    data class Named(
        val preset: Preset,
    ) : TimeWindow

    /** Both days included, in the person's own time zone. */
    data class Custom(
        val from: LocalDate,
        val to: LocalDate,
    ) : TimeWindow

    /** Resolved when the query runs, so "Last 7 days" is measured from that moment. */
    fun bounds(
        now: Instant,
        zone: ZoneId,
    ): TimeBounds {
        val today = now.atZone(zone).toLocalDate()

        fun start(day: LocalDate) = day.atStartOfDay(zone).toInstant()
        return when (this) {
            is Named ->
                when (preset) {
                    Preset.Today -> TimeBounds(start(today), now)
                    Preset.SinceYesterday -> TimeBounds(start(today.minusDays(1)), now)
                    Preset.Last7Days -> TimeBounds(now.minusSeconds(7 * DAY_SECONDS), now)
                    Preset.Last30Days -> TimeBounds(now.minusSeconds(30 * DAY_SECONDS), now)
                }
            is Custom -> TimeBounds(start(from), start(to.plusDays(1)).minusMillis(1))
        }
    }

    companion object {
        private const val DAY_SECONDS = 24 * 3600L

        /** The window a search starts in when the person has picked none. */
        val searchDefault: TimeWindow = Named(Preset.Last30Days)
    }
}

/** Where a semantic query stands while its text-match twin is already on screen. */
sealed interface SemanticPhase {
    /** No semantic query is running or wanted. */
    data object Idle : SemanticPhase

    /** The text matches are showing, provisional, until the tiered result lands. */
    data object Searching : SemanticPhase

    /** The tiered result has replaced the text matches. */
    data object Ready : SemanticPhase

    /** The server could not embed the query in time (503); the text matches stay. */
    data object Unavailable : SemanticPhase

    /** Any other failure; the text matches stay and the message is shown. */
    data class Failed(
        val message: String,
    ) : SemanticPhase

    companion object {
        fun outcome(error: ApiError): SemanticPhase =
            if (error.statusCode == SERVICE_UNAVAILABLE) Unavailable else Failed(error.userMessage)

        private const val SERVICE_UNAVAILABLE = 503
    }
}

/** What the filter box does with an id: it is matched against what is loaded, never sent to the server. */
object SessionFilter {
    private val ID_FRAGMENT = Regex("[0-9a-fA-F-]{8,}")

    /** Hex digits and dashes only, at least 8 of them: short all-hex words ("cafe", "beef") stay ordinary search text. */
    fun looksLikeIdFragment(query: String): Boolean = ID_FRAGMENT.matches(query.trim())

    /** A plain substring of the session's own id or Claude's conversation id; never fuzzy. */
    fun idMatches(
        query: String,
        session: Session,
    ): Boolean {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return true
        return listOfNotNull(session.id, session.claudeSessionId).any { needle in it.lowercase() }
    }
}

/** A search hit: the session and, for a semantic one, the tier the server put it in (1 likely, 2 less likely). */
data class SearchResult(
    val session: Session,
    val tier: Int?,
)

data class SessionSearchState(
    /** Whether the search field is open. */
    val open: Boolean = false,
    /** What the person typed, as typed. */
    val text: String = "",
    /** The typed text once typing paused; what the server was asked. */
    val committed: String = "",
    /** Search reads meaning unless the person switches it to text. */
    val semantic: Boolean = true,
    val window: TimeWindow? = null,
    val results: List<SearchResult> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val semanticPhase: SemanticPhase = SemanticPhase.Idle,
    /** The shown search was cut to the limit asked for, so older matches exist that it does not list. */
    val truncated: Boolean = false,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
) {
    val isIdQuery: Boolean get() = SessionFilter.looksLikeIdFragment(text)

    /** The text the server is asked to match; null for an id fragment or an empty box. */
    val effectiveQuery: String? get() = committed.takeIf { !isIdQuery && it.isNotEmpty() }

    /** Whether the rows are the server's answer instead of the live list. */
    val isServerFiltered: Boolean get() = effectiveQuery != null || window != null

    val semanticStatus: SemanticPhase
        get() = if (semantic && effectiveQuery != null) semanticPhase else SemanticPhase.Idle
}

/**
 * The search over every session, not only the loaded pages: a text match answers at once and, in the
 * default mode, is replaced by the tiered match on meaning when that lands. With no text but a time
 * window it is a browse of that window, paged. Only the newest request may write a result; a slower,
 * older answer is dropped.
 */
class SessionSearchStore(
    private val remote: SessionsRemote,
    private val scope: CoroutineScope,
    private val list: SessionListStore,
    private val debounceMs: Long = DEBOUNCE_MS,
    private val now: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val _state = MutableStateFlow(SessionSearchState())
    val state: StateFlow<SessionSearchState> = _state.asStateFlow()

    private var generation = 0
    private var cursor: String? = null
    private var debounceJob: Job? = null
    private var textJob: Job? = null
    private var semanticJob: Job? = null
    private var moreJob: Job? = null
    private var windowCameWithSearch = false
    private var resultsKey: String? = null

    init {
        scope.launch {
            list.changes.collect { change ->
                _state.update { state ->
                    when (change) {
                        is SessionChange.Replaced ->
                            state.copy(
                                results =
                                    state.results.map {
                                        if (it.session.id ==
                                            change.session.id
                                        ) {
                                            it.copy(session = change.session)
                                        } else {
                                            it
                                        }
                                    },
                            )
                        is SessionChange.Removed ->
                            state.copy(results = state.results.filter { it.session.id != change.id })
                    }
                }
            }
        }
    }

    /** The search field opened or closed. An opened search looks at the last 30 days unless a window is set; that one leaves with the search. */
    fun setOpen(open: Boolean) {
        if (open == _state.value.open) return
        if (open) {
            _state.update { it.copy(open = true) }
            if (_state.value.window == null) {
                windowCameWithSearch = true
                _state.update { it.copy(window = TimeWindow.searchDefault) }
                refetch()
            }
        } else {
            debounceJob?.cancel()
            val dropWindow = windowCameWithSearch
            windowCameWithSearch = false
            _state.update {
                it.copy(open = false, text = "", committed = "", window = if (dropWindow) null else it.window)
            }
            refetch()
        }
    }

    /** Every keystroke. An id fragment or an empty box answers at once; anything else commits after typing pauses. */
    fun updateText(text: String) {
        _state.update { it.copy(text = text) }
        debounceJob?.cancel()
        if (SessionFilter.looksLikeIdFragment(text) || text.isBlank()) {
            _state.update { it.copy(committed = "") }
            refetch()
            return
        }
        debounceJob =
            scope.launch {
                delay(debounceMs)
                _state.update { it.copy(committed = text.trim()) }
                refetch()
            }
    }

    /** The keyboard's search key: answers now instead of waiting out the pause. */
    fun commitNow() {
        val current = _state.value
        if (current.isIdQuery || current.text.isBlank()) return
        debounceJob?.cancel()
        _state.update { it.copy(committed = it.text.trim()) }
        refetch()
    }

    fun setSemantic(semantic: Boolean) {
        _state.update { it.copy(semantic = semantic) }
        refetch()
    }

    /** A time window, or null to clear it. A discrete choice, so it answers at once. */
    fun setWindow(window: TimeWindow?) {
        windowCameWithSearch = false
        _state.update { it.copy(window = window) }
        refetch()
    }

    private fun refetch() {
        val current = _state.value
        val query = current.effectiveQuery
        val window = current.window
        textJob?.cancel()
        semanticJob?.cancel()
        moreJob?.cancel()
        generation++
        val mine = generation
        if (query == null && window == null) {
            resultsKey = null
            cursor = null
            _state.update {
                it.copy(
                    results = emptyList(),
                    loading = false,
                    loadingMore = false,
                    error = null,
                    semanticPhase = SemanticPhase.Idle,
                    truncated = false,
                    hasMore = false,
                )
            }
            return
        }
        val bounds = window?.bounds(now(), zone())
        val key = "${query.orEmpty()}\u0000${current.semantic}\u0000$window"
        val keep = key == resultsKey
        _state.update {
            it.copy(
                results = if (keep) it.results else emptyList(),
                loading = true,
                loadingMore = false,
                error = null,
                truncated = false,
                semanticPhase = if (current.semantic && query != null) SemanticPhase.Searching else SemanticPhase.Idle,
            )
        }
        textJob =
            scope.launch {
                if (query != null) searchText(mine, query, bounds, key) else browse(mine, bounds, key)
            }
        if (current.semantic && query != null) semanticJob = scope.launch { searchMeaning(mine, query, bounds, key) }
    }

    private suspend fun searchText(
        mine: Int,
        query: String,
        bounds: TimeBounds?,
        key: String,
    ) {
        try {
            val page = remote.search(query, SessionSearchMode.Fuzzy, SEARCH_LIMIT, bounds)
            if (mine != generation) return
            list.remember(page.hits.map { it.session })
            // The tiered result may have landed first; the text matches never replace it. A text hit has no tier:
            // the answer is the list narrowed, newest activity first.
            if (_state.value.semanticPhase != SemanticPhase.Ready) {
                val sorted =
                    page.hits.map { SearchResult(it.session, null) }.sortedByDescending { activity(it.session) }
                _state.update { it.copy(results = sorted, truncated = page.truncated, hasMore = false) }
                cursor = null
                resultsKey = key
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (mine == generation) _state.update { it.copy(error = e.userMessage) }
        }
        if (mine == generation) _state.update { it.copy(loading = false) }
    }

    private suspend fun searchMeaning(
        mine: Int,
        query: String,
        bounds: TimeBounds?,
        key: String,
    ) {
        try {
            val page = remote.search(query, SessionSearchMode.Semantic, SEARCH_LIMIT, bounds)
            if (mine != generation) return
            list.remember(page.hits.map { it.session })
            _state.update {
                it.copy(
                    results = page.hits.map { hit -> SearchResult(hit.session, hit.ranking.tier) },
                    truncated = page.truncated,
                    hasMore = false,
                    semanticPhase = SemanticPhase.Ready,
                    loading = false,
                )
            }
            cursor = null
            resultsKey = key
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (mine == generation) _state.update { it.copy(semanticPhase = SemanticPhase.outcome(e)) }
        }
    }

    private suspend fun browse(
        mine: Int,
        bounds: TimeBounds?,
        key: String,
    ) {
        try {
            val page = remote.firstPage(PAGE_SIZE, bounds)
            if (mine != generation) return
            list.remember(page.sessions)
            cursor = page.nextCursor
            resultsKey = key
            _state.update {
                it.copy(results = page.sessions.map { s -> SearchResult(s, null) }, hasMore = page.nextCursor != null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (mine == generation) _state.update { it.copy(error = e.userMessage) }
        }
        if (mine == generation) _state.update { it.copy(loading = false) }
    }

    /** The next page of a browse; a ranked search result has no next page. */
    fun loadMore() {
        val current = _state.value
        val next = cursor ?: return
        if (current.effectiveQuery != null || current.window == null || current.loading || current.loadingMore) return
        val mine = generation
        val bounds = current.window.bounds(now(), zone())
        _state.update { it.copy(loadingMore = true) }
        moreJob =
            scope.launch {
                try {
                    val page = remote.nextPage(next, PAGE_SIZE, bounds)
                    if (mine != generation) return@launch
                    list.remember(page.sessions)
                    cursor = page.nextCursor
                    _state.update {
                        val seen = it.results.mapTo(HashSet()) { r -> r.session.id }
                        it.copy(
                            results =
                                it.results +
                                    page.sessions.filter { s -> s.id !in seen }.map { s -> SearchResult(s, null) },
                            hasMore = page.nextCursor != null,
                            loadingMore = false,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    if (mine == generation) _state.update { it.copy(loadingMore = false) }
                }
            }
    }

    private fun activity(session: Session): String = session.lastActivityAt ?: session.createdAt.orEmpty()

    companion object {
        /** Typed text waits this long for more typing before a request goes out. */
        const val DEBOUNCE_MS = 300L

        /** The most the server returns for one search; the list realises its rows lazily, so asking for all costs one response. */
        const val SEARCH_LIMIT = 500
        const val PAGE_SIZE = SessionListStore.PAGE_SIZE
    }
}
