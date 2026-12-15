package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.ReportFacets
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the reader stopped in the list [queryIdentity] names: the first row in view by identity, and how far its top is scrolled off. */
data class ReportViewport(
    val queryIdentity: String,
    val reportId: String,
    val offsetPx: Int,
)

/** What the Reports list draws. */
data class ReportListState(
    val query: ReportListQuery = ReportListQuery(),
    /** The server's order, newest first; the reader pages through it in this order. */
    val reports: List<DynamicReport> = emptyList(),
    val facets: ReportFacets? = null,
    val loading: Boolean = false,
    /** False until a read for the current [query] answered, so an empty list is not mistaken for a loading one. */
    val loaded: Boolean = false,
    val hasMore: Boolean = false,
    /** Why the last read failed. */
    val loadError: String? = null,
    /** Why the last write failed; the next write that works clears it. */
    val error: String? = null,
) {
    val rows: List<ReportRow> get() = reports.map(ReportRow::of)
}

/**
 * The Reports list of one sign-in: the caller's reports under the chosen view, types and search, newest
 * first, paged by the oldest `created_at` held, and the facets of the whole list. Rows already shown
 * stay while a newer read of the same list is under way, so a refresh moves nothing under the reader;
 * a change of filters empties the list, since it is another list. Read again on the stream's `reports`
 * signal and on every stream (re)connect ([refreshOn]).
 */
class ReportListStore(
    private val remote: ReportsRemote,
    private val scope: CoroutineScope,
    private val settings: ReportListSettings = InMemoryReportListSettings(),
    refreshOn: Flow<Unit> = emptyFlow(),
) {
    private val mutableState =
        MutableStateFlow(ReportListState(query = ReportListQuery(settings.view, settings.types)))
    val state: StateFlow<ReportListState> = mutableState.asStateFlow()

    /**
     * Where the reader left the list. Kept here, beside the rows it names, so a list reopened after a report
     * lands on the same row at the same offset: the screen is rebuilt, the store is not.
     */
    var viewport: ReportViewport? = null
        private set

    private var armed: Pair<String, ReportPath>? = null

    /**
     * The list as shown now becomes the path of the report about to open from it, for that one report: a
     * report opened any other way (a link, a session's reply) has no path and pages nowhere.
     */
    fun armPath(openedId: String) {
        val current = state.value
        armed = openedId to ReportPath(current.reports.map { it.id }, current.query.view)
    }

    /** The path armed for [openedId], once; null for any other report. */
    fun takePath(openedId: String): ReportPath? = armed?.takeIf { it.first == openedId }?.second.also { armed = null }

    /** Reads are numbered as they start; only the newest one applies. */
    private var loadSequence = 0

    init {
        scope.launch { refreshOn.collect { refresh() } }
    }

    /**
     * Runs [block] in the store's own scope: a write started from a screen that is left a moment later still
     * finishes, and a read for a changed filter is not cancelled half way, leaving the list empty.
     */
    fun launch(block: suspend ReportListStore.() -> Unit) {
        scope.launch { block() }
    }

    /** The reader's place in the list now; null at the very top. */
    fun noteViewport(place: ReportViewport?) {
        viewport = place
    }

    /** The viewport if it belongs to the list shown now. */
    fun viewportOfCurrentList(): ReportViewport? = viewport?.takeIf { it.queryIdentity == state.value.query.identity }

    /** Changes the filters and reads the list again; a different list starts empty. */
    suspend fun setQuery(next: ReportListQuery) {
        if (next == state.value.query) return
        if (next.view != settings.view) settings.view = next.view
        if (next.types != settings.types) settings.types = next.types
        viewport = null
        mutableState.update {
            it.copy(query = next, reports = emptyList(), loaded = false, hasMore = false, loadError = null)
        }
        refresh()
    }

    /** Reads the newest page again under the current filters, replacing what is held. */
    suspend fun refresh() {
        val sequence = ++loadSequence
        val query = state.value.query
        mutableState.update { it.copy(loading = true) }
        try {
            val response = remote.list(query, null)
            if (sequence != loadSequence) return
            mutableState.update {
                it.copy(
                    reports = response.reports,
                    facets = response.facets ?: it.facets,
                    hasMore = response.reports.size >= PAGE_SIZE,
                    loaded = true,
                    loadError = null,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            if (sequence == loadSequence) mutableState.update { it.copy(loadError = message(error, LOAD_FAILED)) }
        } finally {
            if (sequence == loadSequence) mutableState.update { it.copy(loading = false) }
        }
    }

    /** The next, older page. */
    suspend fun loadMore() {
        val current = state.value
        val last = current.reports.lastOrNull() ?: return
        if (!current.hasMore) return
        val sequence = loadSequence
        try {
            val response = remote.list(current.query, last.createdAt)
            if (sequence != loadSequence) return
            mutableState.update { state ->
                val known = state.reports.map { it.id }.toSet()
                state.copy(
                    reports = state.reports + response.reports.filter { it.id !in known },
                    hasMore = response.reports.size >= PAGE_SIZE,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            mutableState.update { it.copy(error = message(error, LOAD_FAILED)) }
        }
    }

    suspend fun markUnread(id: String) =
        write(
            "The report could not be marked unread.",
        ) { replace(remote.markUnread(id)) }

    /** Read without opening it; the server counts it as an open, as its read route always does. */
    suspend fun markRead(id: String) {
        val report = state.value.reports.firstOrNull { it.id == id } ?: return
        write("The report could not be marked read.") { replace(remote.markRead(report)) }
    }

    /** Into the archive or out of it; either way the row leaves the view it was in. */
    suspend fun setArchived(
        id: String,
        archived: Boolean,
    ) = write("The report could not be moved.") {
        remote.setArchived(id, archived)
        remove(id)
    }

    /**
     * The reports shown, read. With only the view narrowing the list, that is every unread report, which the
     * server marks in one call; otherwise each shown unread report is marked.
     */
    suspend fun markAllRead() =
        write("The reports could not be marked read.") {
            val current = state.value
            if (current.query.isUnfiltered && current.query.view != ReportListView.Archive) {
                remote.markAllRead()
            } else {
                current.reports.filter { it.unread }.forEach { remote.markRead(it) }
            }
        }

    suspend fun delete(id: String) =
        write("The report could not be deleted.", reload = false) {
            remote.delete(id)
            remove(id)
        }

    /** Gives the report and its open items to [target]; answers whether it moved. */
    suspend fun transfer(
        id: String,
        target: ReportTransferTarget,
    ): Boolean = write("That could not be moved.") { replace(remote.transfer(id, target)) }

    /** A report deleted from its own screen leaves the list without another request. */
    fun remove(id: String) = mutableState.update { state -> state.copy(reports = state.reports.filter { it.id != id }) }

    /** A report read or changed elsewhere: its row takes the new state. */
    fun replace(report: DynamicReport) =
        mutableState.update { state ->
            state.copy(reports = state.reports.map { if (it.id == report.id) report else it })
        }

    fun clearError() = mutableState.update { it.copy(error = null) }

    private suspend fun write(
        fallback: String,
        reload: Boolean = true,
        call: suspend () -> Unit,
    ): Boolean {
        val done =
            try {
                call()
                mutableState.update { it.copy(error = null) }
                true
            } catch (error: CancellationException) {
                throw error
            } catch (error: ApiError) {
                mutableState.update { it.copy(error = message(error, fallback)) }
                false
            }
        if (reload) refresh()
        return done
    }

    private fun message(
        error: ApiError,
        fallback: String,
    ): String = if (error is ApiError.Decoding) fallback else error.userMessage

    companion object {
        /** The server's default page; a shorter answer is the last page. */
        const val PAGE_SIZE = 100
        private const val LOAD_FAILED = "The reports could not be loaded."
    }
}
