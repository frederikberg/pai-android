package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.cache.DiskStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer

/** One row of the list as drawn: the session, and for a semantic hit its tier. */
data class SessionListItem(
    val session: Session,
    val tier: Int?,
    /** The first "less likely" row of a tiered result: a divider is drawn above it. */
    val startsLessLikely: Boolean,
) {
    val id: String get() = session.id
}

/** Why no rows are showing. */
enum class ListEmpty { None, Loading, NoSessionsYet, NoMatchingSessions, SearchingByMeaning }

/** What the session list screen draws, derived in one place from the live list and the search. */
data class SessionListContent(
    val items: List<SessionListItem>,
    val empty: ListEmpty,
    val hasMore: Boolean,
    val loadingMore: Boolean,
    val semanticStatus: SemanticPhase,
    /** The shown search was cut short: older matches exist that it does not list. */
    val truncated: Boolean,
    /** A search's own failure, or the live list's last failed read. */
    val error: String?,
)

object SessionListContents {
    fun of(
        list: SessionListState,
        search: SessionSearchState,
    ): SessionListContent {
        val serverFiltered = search.isServerFiltered
        val source: List<SearchResult> =
            if (serverFiltered) search.results else list.rows.map { SearchResult(it, null) }
        // Scope and "hide closed" narrow every source, search results included, and sit after the search.
        val scoped =
            source.filter {
                list.scope.includes(
                    it.session,
                ) &&
                    !(list.hideClosed && SessionRows.hasGreyDot(it.session))
            }
        val listed = scoped.filter { SessionRows.isListed(it.session) }
        val matched =
            if (search.isIdQuery) listed.filter { SessionFilter.idMatches(search.text, it.session) } else listed
        val tiered = search.semanticStatus == SemanticPhase.Ready
        // The live list is already held in order. A tiered result keeps the server's order: pinning would lift a less-likely
        // row above the divider that introduces it.
        val ordered = if (tiered || !serverFiltered) matched else pinnedFirst(matched)
        val divider = if (tiered) ordered.indexOfFirst { (it.tier ?: 0) >= LESS_LIKELY_TIER } else -1
        val items = ordered.mapIndexed { index, hit -> SessionListItem(hit.session, hit.tier, index == divider) }
        return SessionListContent(
            items = items,
            empty = emptyOf(items, list, search, serverFiltered),
            hasMore =
                if (search.isIdQuery) {
                    false
                } else if (serverFiltered) {
                    search.hasMore
                } else {
                    list.hasMore
                },
            loadingMore = if (serverFiltered) search.loadingMore else list.loadingMore,
            semanticStatus = search.semanticStatus,
            truncated = serverFiltered && search.effectiveQuery != null && search.truncated,
            error =
                if (serverFiltered) {
                    search.error ?: (search.semanticStatus as? SemanticPhase.Failed)?.message
                } else {
                    list.refreshError
                },
        )
    }

    private fun emptyOf(
        items: List<SessionListItem>,
        list: SessionListState,
        search: SessionSearchState,
        serverFiltered: Boolean,
    ): ListEmpty =
        when {
            items.isNotEmpty() -> ListEmpty.None
            serverFiltered && search.loading -> ListEmpty.Loading
            !serverFiltered && list.phase == SessionListPhase.Loading -> ListEmpty.Loading
            search.semanticStatus == SemanticPhase.Searching -> ListEmpty.SearchingByMeaning
            list.phase is SessionListPhase.Failed && !serverFiltered -> ListEmpty.None
            !serverFiltered && list.rows.isEmpty() && !list.hasMore -> ListEmpty.NoSessionsYet
            else -> ListEmpty.NoMatchingSessions
        }

    private fun pinnedFirst(hits: List<SearchResult>): List<SearchResult> {
        val pinned = hits.filter { it.session.pinnedAt != null }.sortedBy { it.session.pinnedAt }
        return pinned + hits.filter { it.session.pinnedAt == null }
    }

    private const val LESS_LIKELY_TIER = 2
}

/** The first page kept in the app's cache; reads and writes run off the caller's thread. */
class DiskSessionListCache(
    private val store: DiskStore,
) : SessionListCache {
    override suspend fun read(): List<Session>? = withContext(Dispatchers.IO) { store.read(DOCUMENT, SERIALIZER) }

    override suspend fun write(rows: List<Session>) =
        withContext(Dispatchers.IO) { store.write(DOCUMENT, SERIALIZER, rows) }

    private companion object {
        const val DOCUMENT = "first-page"
        val SERIALIZER = ListSerializer(Session.serializer())
    }
}
