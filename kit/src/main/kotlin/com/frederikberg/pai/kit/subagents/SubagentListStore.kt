package com.frederikberg.pai.kit.subagents

import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.kit.api.SessionsPage
import com.frederikberg.pai.kit.api.listSessions
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The one read the subagent list needs: a page of one conversation's subagents. */
fun interface SubagentPages {
    suspend fun page(
        parentSessionId: String,
        cursor: String?,
    ): SessionsPage
}

class ApiSubagentPages(
    private val api: ApiClient,
) : SubagentPages {
    override suspend fun page(
        parentSessionId: String,
        cursor: String?,
    ) = api.listSessions(cursor = cursor, limit = PAGE_SIZE, kind = SessionKind.Subagent.raw, parent = parentSessionId)

    private companion object {
        const val PAGE_SIZE = 100
    }
}

data class SubagentListState(
    val subagents: List<Session> = emptyList(),
    val isLoading: Boolean = false,
    /** False until the first page answered or failed, so an empty list is not mistaken for a loading one. */
    val loaded: Boolean = false,
    val error: String? = null,
    val hasMore: Boolean = false,
)

/**
 * One conversation's own subagents, newest activity first. Kept current by the parent session's own
 * `activity_counts.agents` ([noteParentAgentsCount]), not by a stream of its own: the screen can be
 * opened for a session that is not the open one, and the parent's count is kept current by the
 * session list regardless of what is on screen.
 */
class SubagentListStore(
    private val parentSessionId: String,
    private val pages: SubagentPages,
) {
    private val mutableState = MutableStateFlow(SubagentListState())
    val state: StateFlow<SubagentListState> = mutableState.asStateFlow()
    private var nextCursor: String? = null

    /** The parent's agent count last observed: the first observation is a baseline, never itself a change. */
    private var lastKnownAgents: Int? = null

    /** The first load, or a reload from the top. */
    suspend fun loadInitial() {
        nextCursor = null
        mutableState.value = SubagentListState(isLoading = true)
        loadPage(null)
    }

    suspend fun loadMore() {
        val cursor = nextCursor ?: return
        if (state.value.isLoading) return
        mutableState.update { it.copy(isLoading = true) }
        loadPage(cursor)
    }

    private suspend fun loadPage(cursor: String?) {
        try {
            val page = pages.page(parentSessionId, cursor)
            nextCursor = page.nextCursor
            mutableState.update {
                it.copy(
                    subagents = if (cursor == null) own(page) else it.subagents + own(page),
                    hasMore = page.nextCursor != null,
                    error = null,
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            mutableState.update { it.copy(error = error.userMessage) }
        } finally {
            mutableState.update { it.copy(isLoading = false, loaded = true) }
        }
    }

    /**
     * Called whenever the parent's agent count is observed. A change is the cue to read the newest
     * page again; the first call only records the baseline.
     */
    suspend fun noteParentAgentsCount(count: Int) {
        val previous = lastKnownAgents
        lastKnownAgents = count
        if (previous != null && previous != count) refreshTopPage()
    }

    /**
     * Reads only the newest page and folds it into what is loaded: an existing row is replaced where
     * it stands and only a genuinely new subagent is added in front, so nothing shifts under a reader
     * further down and the older pages already loaded stay.
     */
    private suspend fun refreshTopPage() {
        val fresh =
            try {
                own(pages.page(parentSessionId, null))
            } catch (error: CancellationException) {
                throw error
            } catch (_: ApiError) {
                return
            }
        mutableState.update { state ->
            val known = state.subagents.map { it.id }.toSet()
            val byId = fresh.associateBy { it.id }
            state.copy(subagents = fresh.filter { it.id !in known } + state.subagents.map { byId[it.id] ?: it })
        }
    }

    /** Only rows that are this parent's own subagents: the server filters, nothing here draws one that is not. */
    private fun own(page: SessionsPage): List<Session> =
        page.sessions.filter { it.kind == SessionKind.Subagent && it.parentSessionId == parentSessionId }
}
