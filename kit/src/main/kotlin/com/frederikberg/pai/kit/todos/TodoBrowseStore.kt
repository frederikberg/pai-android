package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoExplainRequest
import com.frederikberg.pai.contract.TodoLogbookAnswer
import com.frederikberg.pai.contract.TodoPerson
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.contract.TodoRecent
import com.frederikberg.pai.contract.TodoSearchAnswer
import com.frederikberg.pai.contract.TodoSearchRequest
import com.frederikberg.pai.contract.TodoUpcomingAnswer
import com.frederikberg.pai.kit.api.explainTodoQuery
import com.frederikberg.pai.kit.api.getTodoViewCounts
import com.frederikberg.pai.kit.api.getTodosLogbook
import com.frederikberg.pai.kit.api.getTodosPeople
import com.frederikberg.pai.kit.api.getTodosUpcoming
import com.frederikberg.pai.kit.api.queryTodos
import com.frederikberg.pai.kit.api.rememberTodoRecent
import com.frederikberg.pai.kit.api.searchTodos
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlin.coroutines.CoroutineContext

/** The days ahead with what is late, which the server's days do not hold in one piece. */
@Serializable
data class TodoAhead(
    val days: TodoUpcomingAnswer = TodoUpcomingAnswer(),
    val late: List<Todo> = emptyList(),
)

data class TodoBrowseState(
    val ahead: TodoAhead? = null,
    val aheadFailed: Boolean = false,
    val logbook: TodoLogbookAnswer? = null,
    val logbookFailed: Boolean = false,
    /** Open todos by view. */
    val counts: Map<String, Int> = emptyMap(),
    /** Why a view cannot be read any more, by view. */
    val broken: Map<String, String> = emptyMap(),
)

/** What the server says about a view's query. */
sealed interface QueryReading {
    data object Good : QueryReading

    data class Bad(
        val words: String,
    ) : QueryReading

    /** It could not be asked. */
    data object Unknown : QueryReading
}

/**
 * The reads for finding todos: the days ahead, the logbook, the counts of the views, search and the people to share
 * with. It writes nothing but what was opened from search; the person's changes are laid over it by [TodosStore].
 */
class TodoBrowseStore(
    private val api: ApiClient,
    private val todos: TodosStore,
    private val cache: DiskStore,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val _state = MutableStateFlow(TodoBrowseState())
    val state: StateFlow<TodoBrowseState> = _state.asStateFlow()

    /** Reads the days ahead; until the first answer the ones kept from the last time are shown. */
    suspend fun loadAhead() {
        if (_state.value.ahead == null) {
            withContext(io) { cache.read(AHEAD_DOC, TodoAhead.serializer()) }?.let(::showAhead)
        }
        try {
            // One day back is today itself, which the days ahead leave out.
            val days = api.getTodosUpcoming(days = AHEAD_DAYS, before = 1)
            val late = api.queryTodos(TodoQueryRequest(LATE, group = "none", tree = "flat", sort = "when"))
            val ahead = TodoAhead(days, late.todos.filter { it.context != true })
            showAhead(ahead)
            withContext(io) { cache.write(AHEAD_DOC, TodoAhead.serializer(), ahead) }
        } catch (e: ApiError) {
            _state.update { it.copy(aheadFailed = true) }
        }
    }

    private fun showAhead(ahead: TodoAhead) {
        todos.reveal(ahead.late + ahead.days.todos.values)
        _state.update { it.copy(ahead = ahead, aheadFailed = false) }
    }

    /** Reads the logbook from its newest day on, as far back as it was shown. */
    suspend fun loadLogbook() {
        if (_state.value.logbook == null) {
            withContext(io) { cache.read(LOG_DOC, TodoLogbookAnswer.serializer()) }?.let(::showLogbook)
        }
        try {
            val first = api.getTodosLogbook()
            var all = first
            val shown =
                _state.value.logbook
                    ?.entries() ?: 0
            while (all.nextCursor != null &&
                all.entries() < shown
            ) {
                all = all.followedBy(api.getTodosLogbook(all.nextCursor))
            }
            showLogbook(all)
            withContext(io) { cache.write(LOG_DOC, TodoLogbookAnswer.serializer(), first) }
        } catch (e: ApiError) {
            _state.update { it.copy(logbookFailed = true) }
        }
    }

    suspend fun loadMoreLogbook() {
        val shown = _state.value.logbook ?: return
        val cursor = shown.nextCursor ?: return
        try {
            val next = api.getTodosLogbook(cursor)
            if (_state.value.logbook === shown) showLogbook(shown.followedBy(next))
        } catch (e: ApiError) {
            // What is there stays; reaching the end again asks again.
        }
    }

    private fun showLogbook(logbook: TodoLogbookAnswer) {
        todos.reveal(logbook.todos.values)
        _state.update { it.copy(logbook = logbook, logbookFailed = false) }
    }

    private fun TodoLogbookAnswer.entries() = days.sumOf { it.entries.size }

    private fun TodoLogbookAnswer.followedBy(next: TodoLogbookAnswer): TodoLogbookAnswer {
        val last = days.lastOrNull()
        val same = next.days.firstOrNull()?.takeIf { it.date == last?.date }
        val joined =
            if (last != null && same != null) {
                days.dropLast(1) + last.copy(entries = (last.entries + same.entries).distinctBy { it.completionId }) +
                    next.days.drop(1)
            } else {
                days + next.days
            }
        return TodoLogbookAnswer(joined, todos + next.todos, next.nextCursor)
    }

    suspend fun loadCounts() {
        try {
            val views = api.getTodoViewCounts().views
            _state.update {
                it.copy(
                    counts = views.mapNotNull { v -> v.count?.let { n -> v.id to n } }.toMap(),
                    broken = views.mapNotNull { v -> v.error?.let { e -> v.id to e } }.toMap(),
                )
            }
        } catch (e: ApiError) {
            // The names lead there without their numbers.
        }
    }

    /** What the server finds for [text]; null when it could not be asked. */
    suspend fun search(
        text: String,
        cursor: String? = null,
    ): TodoSearchAnswer? =
        try {
            api.searchTodos(TodoSearchRequest(text, cursor)).also { found ->
                todos.reveal((listOfNotNull(found.top) + found.todos + found.fewer).map { it.todo })
            }
        } catch (e: ApiError) {
            null
        }

    /** Something was opened from search; every device then offers it before anything is typed. */
    suspend fun opened(recent: TodoRecent) {
        try {
            api.rememberTodoRecent(recent)
        } catch (e: ApiError) {
            // A list of what was looked at lately is not worth a word when it misses one.
        }
    }

    /** The people a list can be shared with; null when they could not be read. */
    suspend fun people(): List<TodoPerson>? =
        try {
            api.getTodosPeople().people
        } catch (e: ApiError) {
            null
        }

    suspend fun read(query: String): QueryReading =
        try {
            api.explainTodoQuery(TodoExplainRequest(query))
            QueryReading.Good
        } catch (e: ApiError) {
            if (e.isTransient) QueryReading.Unknown else QueryReading.Bad(e.userMessage)
        }

    private companion object {
        const val AHEAD_DAYS = 14
        const val LATE = "when:<today OR deadline:<today"
        const val AHEAD_DOC = "todos-ahead"
        const val LOG_DOC = "todos-logbook"
    }
}

/** A search as a view would keep it. */
data class KeptSearch(
    val name: String,
    val query: String,
)

/** What an answer offers beyond the todos it found. An answer to an earlier text offers nothing. */
object TodoSearching {
    /**
     * The search as a view. What the server offers to keep is kept as it says; plain words are kept once the whole line
     * reads, and never a bare number, which names one todo and is no search.
     */
    fun keep(
        answer: TodoSearchAnswer?,
        text: String,
    ): KeptSearch? {
        val name = text.trim()
        if (answer == null || name.isEmpty() || answer.query.raw != text) return null
        answer.offers.firstOrNull { it.kind == "save_view" && !it.q.isNullOrEmpty() }?.q?.let {
            return KeptSearch(name, it)
        }
        val query = answer.query.normalized.trim()
        val whole =
            query.isNotEmpty() &&
                answer.query.issues.isEmpty() &&
                answer.query.pending == null &&
                answer.query.tokens.none { it.kind == "ref" }
        return if (whole) KeptSearch(name, query) else null
    }

    /** The words the text would be added as a todo with; null when the server does not offer it. */
    fun add(
        answer: TodoSearchAnswer?,
        text: String,
    ): String? =
        answer
            ?.takeIf { text.isNotBlank() && it.query.raw == text }
            ?.offers
            ?.firstOrNull { it.kind == "create" }
            ?.let { it.q ?: text }
}
