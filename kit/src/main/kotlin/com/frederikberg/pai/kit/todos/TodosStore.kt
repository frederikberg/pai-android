package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodayAnswer
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.contract.TodoBlob
import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoComposeAnswer
import com.frederikberg.pai.contract.TodoComposeRequest
import com.frederikberg.pai.contract.TodoDetail
import com.frederikberg.pai.contract.TodoEventsAnswer
import com.frederikberg.pai.contract.TodoParseAnswer
import com.frederikberg.pai.contract.TodoParseRequest
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodoQueryGroup
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.api.applyTodoChange
import com.frederikberg.pai.kit.api.composeTodos
import com.frederikberg.pai.kit.api.getTodo
import com.frederikberg.pai.kit.api.getTodoEvents
import com.frederikberg.pai.kit.api.getTodosMe
import com.frederikberg.pai.kit.api.getTodosToday
import com.frederikberg.pai.kit.api.parseTodo
import com.frederikberg.pai.kit.api.putTodoBlob
import com.frederikberg.pai.kit.api.queryTodos
import com.frederikberg.pai.kit.api.runTodoView
import com.frederikberg.pai.kit.api.undoTodoChange
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.e2e.E2EKey
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID
import kotlin.coroutines.CoroutineContext

/** The calls the Todos app makes; [ApiTodosRemote] is the real one. */
interface TodosRemote {
    suspend fun me(): TodosMe

    suspend fun query(request: TodoQueryRequest): TodoQueryAnswer

    /** A saved view's rows; [cursor] is the end of the ones read before. */
    suspend fun runView(
        id: String,
        cursor: String? = null,
    ): TodoQueryAnswer

    suspend fun today(): TodayAnswer

    suspend fun detail(ref: String): TodoDetail

    suspend fun apply(change: TodoChangeRequest): TodoApplyResult

    /** Takes back the applied change [changeId] as the new change [undoId]. */
    suspend fun undo(
        changeId: String,
        undoId: String,
    ): TodoApplyResult

    suspend fun parse(
        text: String,
        list: String?,
    ): TodoParseAnswer

    /** Reads plain words into the todos they ask for; writes nothing. */
    suspend fun compose(
        text: String,
        list: String?,
    ): TodoComposeAnswer

    suspend fun putBlob(
        bytes: ByteArray,
        contentType: String,
    ): TodoBlob

    suspend fun events(
        after: Long,
        wait: Int,
    ): TodoEventsAnswer
}

class ApiTodosRemote(
    private val api: ApiClient,
) : TodosRemote {
    override suspend fun me() = api.getTodosMe()

    override suspend fun query(request: TodoQueryRequest) = api.queryTodos(request)

    override suspend fun runView(
        id: String,
        cursor: String?,
    ) = api.runTodoView(id, cursor)

    override suspend fun today() = api.getTodosToday()

    override suspend fun detail(ref: String) = api.getTodo(ref)

    override suspend fun apply(change: TodoChangeRequest) = api.applyTodoChange(change)

    override suspend fun undo(
        changeId: String,
        undoId: String,
    ) = api.undoTodoChange(changeId, undoId)

    override suspend fun parse(
        text: String,
        list: String?,
    ) = api.parseTodo(TodoParseRequest(text, list))

    override suspend fun compose(
        text: String,
        list: String?,
    ) = api.composeTodos(TodoComposeRequest(text, list))

    override suspend fun putBlob(
        bytes: ByteArray,
        contentType: String,
    ) = api.putTodoBlob(bytes, contentType)

    override suspend fun events(
        after: Long,
        wait: Int,
    ) = api.getTodoEvents(after, wait)
}

/** One change waiting to be sent; [ops] are the server's own op objects, resent byte for byte. */
@Serializable
data class QueuedChange(
    val changeId: String,
    val ops: List<JsonObject>,
    val summary: String? = null,
)

@Serializable
private data class OutboxFile(
    val v: Int = 1,
    val changes: List<QueuedChange> = emptyList(),
)

/** A todo the person added that the server has not shown back yet. */
data class PendingTodo(
    val todo: Todo,
    /** As this phone reads it: an encrypted one's real title. */
    val title: String,
    /** The page it was added on, which draws it until a read of that page holds it. */
    val pageKey: String?,
)

/**
 * A change of the person's that what the server last answered does not show yet: drawn over it from the moment it is
 * made until a read that began after the server took it.
 */
data class DrawnChange(
    val changeId: String,
    val ops: List<JsonObject>,
    /** The page an added todo is drawn on; null for one that page would not show. */
    val pageKey: String? = null,
    val applied: Boolean = false,
    /** The todos the server answered the change with: their own copies say it already. */
    val answered: Set<String> = emptySet(),
)

/** How a list's page is arranged on this phone; the values are the query's own. */
@Serializable
data class PageOrder(
    val group: String = "none",
    val sort: String = "hand",
)

/** A todo ticked during the tick grace: the change that ticked it, and the day it had then. */
data class TickedRow(
    val changeId: String,
    val day: String?,
)

/** What became of a change ([TodosStore.settle]). */
sealed interface Settled {
    data class Taken(
        val answer: TodoApplyResult?,
    ) : Settled

    /** The server will never take it; [words] say why. */
    data class Refused(
        val words: String,
    ) : Settled

    /** It is kept on the phone and sent once there is a connection. */
    data object Waiting : Settled
}

/** What a press on a todo's circle did ([TodosStore.pressTick]). */
sealed interface TickPress {
    /** Ticked: the change, which a notice offers to undo. */
    data class Done(
        val changeId: String,
    ) : TickPress

    data object Reopened : TickPress

    /** A repeating todo's tick taken back during the grace, by undoing it. */
    data object Undone : TickPress
}

/** A `todo.body` op that was refused; [conflict]: the description was changed elsewhere meanwhile. */
@Serializable
data class UnsavedBody(
    val op: JsonObject,
    val conflict: Boolean,
)

/** A page's rows as the server last answered. */
data class TodoPage(
    val todos: List<Todo> = emptyList(),
    val groups: List<TodoQueryGroup> = emptyList(),
    val total: Int = 0,
    /** Where the rows after these begin; null when these are all. */
    val cursor: String? = null,
    val loaded: Boolean = false,
    val failed: Boolean = false,
)

data class TodosState(
    val me: TodosMe? = null,
    val meFailed: Boolean = false,
    val pages: Map<String, TodoPage> = emptyMap(),
    val details: Map<String, TodoDetail> = emptyMap(),
    val detailFailed: Set<String> = emptySet(),
    /** The person's desk; null until it was read once. */
    val desk: TodoDesk? = null,
    /** The server's newest copies of the todos the person changed lately, for the lists read before that. */
    val newer: Map<String, Todo> = emptyMap(),
    /** What the person did and the answers above do not show yet, oldest first. */
    val drawn: List<DrawnChange> = emptyList(),
    /** How each list is arranged, by its page's key, where that is not by hand. */
    val orders: Map<String, PageOrder> = emptyMap(),
    /** How many changes wait to be sent. */
    val queued: Int = 0,
    /** A sentence for the person: a change the server refused. */
    val notice: String? = null,
    /** The todos ticked during the running tick grace, drawn done in place until it ends. */
    val ticked: Map<String, TickedRow> = emptyMap(),
    /** Counts the graces that ended: the moment the ticked rows leave. */
    val graceEnds: Int = 0,
    /** Whether this phone holds the person's key, so it reads and writes encrypted todos. */
    val keyOnPhone: Boolean = false,
    /** The words of the envelopes on screen that open with the key, by envelope; kept in memory only. */
    val opened: Map<String, String> = emptyMap(),
    /** The title of a todo the server refused to add, for the add line to have it back. */
    val refusedLine: String? = null,
    /** Descriptions the server did not take, by todo: the person's words wait here until they decide. */
    val unsaved: Map<String, UnsavedBody> = emptyMap(),
) {
    private val edits: Map<String, List<JsonObject>> by lazy {
        val byTodo = HashMap<String, MutableList<JsonObject>>()
        drawn.forEach { change ->
            change.ops.forEach { op ->
                val id = op.text("todo") ?: op.text("item")
                if (id != null && id !in change.answered) byTodo.getOrPut(id) { ArrayList() }.add(op)
            }
        }
        byTodo
    }

    /** The todos added here that no answer holds yet. */
    val created: List<Todo> by lazy { pending.map { it.todo } }

    val pending: List<PendingTodo> by lazy {
        drawn.flatMap { change ->
            change.ops.filter { it.text("op") == "todo.create" }.map { op ->
                val todo = latest(createdTodo(op, me?.prefs?.defaultListId))
                PendingTodo(todo, todo.sealedTitle?.let { opened[it] } ?: todo.title, change.pageKey)
            }
        }
    }

    /** [todo] with everything the person did to it since the server's copy was made. */
    fun latest(todo: Todo): Todo {
        val copy = newer[todo.id]?.takeIf { it.version > todo.version }
        val known =
            copy?.copy(
                context = todo.context,
                foldedIds = todo.foldedIds,
                body = copy.body ?: todo.body,
                sealedBody = copy.sealedBody ?: todo.sealedBody.takeIf { copy.sealedTitle != null },
            ) ?: todo
        return edits[todo.id].orEmpty().fold(known) { it, op -> it.with(op) }
    }
}

/**
 * Todos for one sign-in: the person's lists and views, the pages they open, the todo sheet, and a queue
 * of changes that survives a restart and goes out in order. A tick, an add and a rename are drawn at
 * once from what the person did, and a refusal takes them back with a sentence.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodosStore(
    private val remote: TodosRemote,
    private val scope: CoroutineScope,
    private val files: DiskStore,
    private val cache: DiskStore,
    private val inFront: StateFlow<Boolean>,
    /** Fires when the account stream (re)connects: the moment a send that waited for the network retries. */
    private val retryOn: kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.emptyFlow(),
    private val io: CoroutineContext = Dispatchers.IO,
    internal val newId: () -> String = { UUID.randomUUID().toString() },
    /** The person's key while this phone holds it: encrypted todos are opened and written with it. */
    private val key: StateFlow<E2EKey?> = MutableStateFlow(null),
) {
    private val _state = MutableStateFlow(TodosState())
    val state: StateFlow<TodosState> = _state.asStateFlow()

    /**
     * Guards [outbox], [heldReads] and [graceJob]: the screen calls in on the main thread while sends, reads and
     * the grace timer run on the store's scope. Held only for the few lines that touch them, never across a call.
     */
    private val guard = Any()
    private val outbox = ArrayDeque<QueuedChange>()
    private val sending = Mutex()
    private val readingMore = Mutex()
    private var retryAttempt = 0
    private var retryJob: Job? = null

    @Volatile private var restored = false

    /** Reads that arrived during the tick grace and would move rows on screen, the newest per source. */
    private val heldReads = LinkedHashMap<String, () -> Unit>()

    @Volatile private var graceJob: Job? = null

    /** What the latest changes did, by id, so an Undo knows which todos it brings back or takes away. */
    private val recent = LinkedHashMap<String, List<JsonObject>>()

    /** How the latest changes ended, by id, for a form that waits for its own. */
    private val settled = MutableStateFlow<Map<String, Settled>>(emptyMap())

    private val watching = MutableStateFlow(false)
    private var openPage: String? = null
    private var openRef: String? = null
    private var cursor: Long? = null

    init {
        scope.launch {
            restore()
            drain()
        }
        scope.launch {
            combine(watching, inFront) { watch, front -> watch && front }.distinctUntilChanged().collectLatest {
                if (it) {
                    readAgain()
                    follow()
                }
            }
        }
        scope.launch { retryOn.collect { drain() } }
        scope.launch { inFront.collect { if (it) drain() } }
        scope.launch {
            key.collect { held ->
                _state.update { opened(it.copy(keyOnPhone = held != null, opened = emptyMap()), held) }
            }
        }
    }

    // ---- reading

    /** The screen is in front and wants live data: [page] and the todo [ref] are the ones it shows. */
    fun watch(
        page: String?,
        ref: String?,
    ) {
        openPage = page
        openRef = ref
        watching.value = true
        scope.launch {
            page?.let { showCached(it) }
            if (_state.value.me == null) loadMe()
            page?.let { load(it) }
            loadDesk()
            ref?.let { loadDetail(it) }
        }
    }

    fun unwatch() {
        watching.value = false
    }

    /** Looks at another todo (or none) without changing the page. */
    fun showTodo(ref: String?) {
        openRef = ref
        if (ref != null) scope.launch { loadDetail(ref) }
    }

    suspend fun loadMe() {
        try {
            val me = remote.me()
            cursor = me.seq
            _state.update { it.copy(me = me, meFailed = false) }
            withContext(io) { cache.write(ME_DOC, TodosMe.serializer(), me) }
        } catch (e: ApiError) {
            _state.update { it.copy(meFailed = it.me == null) }
        }
    }

    private suspend fun showCached(key: String) {
        if (_state.value.pages[key]?.loaded == true) return
        val kept = withContext(io) { cache.read(pageDoc(key), TodoQueryAnswer.serializer()) } ?: return
        val page = TodoPage(kept.todos, kept.groups, kept.total, kept.nextCursor, loaded = true)
        _state.update { if (it.pages[key]?.loaded == true) it else opened(it.copy(pages = it.pages + (key to page))) }
    }

    /**
     * Reads the page [key]: `l/<list id>`, `v/<view id>`, or `q/<query>` for any query of the server's language (a
     * tag's page is `q/tag:name`). As many rows as were shown are read again; a failed read keeps what the page showed.
     */
    suspend fun load(key: String) {
        try {
            val shown = _state.value.pages[key]?.takeIf { it.loaded }
            var answer = answerOf(key)
            while (answer.nextCursor != null && answer.todos.size < (shown?.todos?.size ?: 0)) {
                answer = answer.followedBy(answerOf(key, answer.nextCursor))
            }
            val page = TodoPage(answer.todos, answer.groups, answer.total, answer.nextCursor, loaded = true)
            if (shown != null && graceJob != null) {
                // The rows stay where they are; their words and dates are the answer's already. They are the rows of
                // this moment, not those from before the read: one taken back meanwhile stays gone.
                val fresh = answer.todos.associateBy { it.id }
                _state.update {
                    val now = it.pages[key] ?: shown
                    opened(
                        it.copy(
                            pages =
                                it.pages + (
                                    key to
                                        now.copy(
                                            todos =
                                                now.todos.map { t ->
                                                    fresh[t.id] ?: t
                                                },
                                        )
                                ),
                        ),
                    )
                }
                synchronized(guard) {
                    heldReads["page:$key"] = { _state.update { opened(it.copy(pages = it.pages + (key to page))) } }
                }
            } else {
                synchronized(guard) { heldReads.remove("page:$key") }
                _state.update { opened(it.copy(pages = it.pages + (key to page))) }
            }
            withContext(io) { cache.write(pageDoc(key), TodoQueryAnswer.serializer(), answer) }
        } catch (e: ApiError) {
            _state.update { s ->
                s.copy(pages = s.pages + (key to (s.pages[key]?.copy(failed = true) ?: TodoPage(failed = true))))
            }
        }
    }

    /** Reads the rows after the ones the page [key] shows; nothing when it shows them all or reads some already. */
    suspend fun loadMore(key: String) {
        val shown = _state.value.pages[key] ?: return
        val cursor = shown.cursor ?: return
        if (!readingMore.tryLock()) return
        try {
            val next = answerOf(key, cursor)
            _state.update { s ->
                val now = s.pages[key]?.takeIf { it.cursor == cursor } ?: return@update s
                val all = TodoQueryAnswer(now.todos, now.groups, now.total).followedBy(next)
                opened(
                    s.copy(
                        pages =
                            s.pages + (
                                key to
                                    now.copy(
                                        todos = all.todos,
                                        groups = all.groups,
                                        cursor = all.nextCursor,
                                    )
                            ),
                    ),
                )
            }
        } catch (e: ApiError) {
            // The rows that are there stay; reaching the end again asks again.
        } finally {
            readingMore.unlock()
        }
    }

    private fun TodoQueryAnswer.followedBy(next: TodoQueryAnswer): TodoQueryAnswer {
        val ids = todos.map { it.id }.toSet()
        val more = next.groups.associateBy { it.key }
        val known = groups.map { it.key }.toSet()
        return next.copy(
            todos = todos + next.todos.filter { it.id !in ids },
            groups =
                groups.map { g -> more[g.key]?.let { g.copy(ids = (g.ids + it.ids).distinct()) } ?: g } +
                    next.groups.filter { it.key !in known },
        )
    }

    private suspend fun answerOf(
        key: String,
        cursor: String? = null,
    ): TodoQueryAnswer {
        val me = _state.value.me
        val order = _state.value.orders[key] ?: PageOrder()

        suspend fun run(q: String) =
            remote.query(TodoQueryRequest(q, group = order.group, tree = "fold", sort = order.sort, cursor = cursor))
        return when {
            key.startsWith("l/") -> run("list:${key.removePrefix("l/")}")
            key.startsWith("q/") -> run(key.removePrefix("q/"))
            key.startsWith("v/") -> {
                val id = key.removePrefix("v/")
                if (me?.views?.none { it.id == id } == true) throw ApiError.Http(404, "Not Found")
                remote.runView(id, cursor)
            }
            else -> throw ApiError.Http(404, "Not Found")
        }
    }

    /** Arranges the page [key] and reads it again; kept on this phone. */
    fun arrange(
        key: String,
        order: PageOrder,
    ) {
        _state.update { it.copy(orders = if (order == PageOrder()) it.orders - key else it.orders + (key to order)) }
        scope.launch {
            withContext(io) { files.write(ORDERS_DOC, ORDERS, _state.value.orders) }
            load(key)
        }
    }

    /** Reads the desk; during the tick grace its order waits like a page's. */
    suspend fun loadDesk() {
        try {
            val answer = remote.today()
            val desk = TodoDesk(answer.desk, answer.todos)
            val shown = _state.value.desk
            if (shown != null && graceJob != null) {
                _state.update { opened(it.copy(desk = shown.copy(todos = shown.todos + answer.todos))) }
                synchronized(guard) { heldReads["desk"] = { _state.update { opened(it.copy(desk = desk)) } } }
            } else {
                synchronized(guard) { heldReads.remove("desk") }
                _state.update { opened(it.copy(desk = desk)) }
            }
        } catch (e: ApiError) {
            // What the desk showed stays; without any, the page is drawn without one.
        }
    }

    /** Everything on screen, read again because the person asked. */
    suspend fun refresh() = readAgain()

    /** The todo with its subtasks, for the sheet; [ref] is its number or id. */
    suspend fun loadDetail(ref: String) {
        try {
            val detail = remote.detail(ref)
            val shown = _state.value.details[ref]
            if (shown != null && graceJob != null) {
                // The subtasks are a list too: one ticked in the sheet keeps its place during the grace.
                val fresh = detail.children.orEmpty().associateBy { it.id }
                val inPlace = shown.copy(todo = detail.todo, children = shown.children?.map { fresh[it.id] ?: it })
                _state.update {
                    opened(it.copy(details = it.details + (ref to inPlace), detailFailed = it.detailFailed - ref))
                }
                synchronized(guard) {
                    heldReads["detail:$ref"] = {
                        _state.update { opened(it.copy(details = it.details + (ref to detail))) }
                    }
                }
            } else {
                synchronized(guard) { heldReads.remove("detail:$ref") }
                _state.update {
                    opened(it.copy(details = it.details + (ref to detail), detailFailed = it.detailFailed - ref))
                }
            }
        } catch (e: ApiError) {
            _state.update { it.copy(detailFailed = it.detailFailed + ref) }
        }
    }

    private suspend fun readAgain() {
        loadMe()
        openPage?.let { load(it) }
        if (openPage != null) loadDesk()
        openRef?.let { loadDetail(it) }
    }

    private suspend fun follow() {
        while (true) {
            try {
                val from = cursor ?: remote.me().also { cursor = it.seq }.seq
                val answer = remote.events(from, FEED_WAIT_SECONDS)
                cursor = answer.head
                if (answer.reset || answer.events.isNotEmpty()) {
                    readAgain()
                } else {
                    delay(IDLE_PAUSE_MS)
                }
            } catch (e: ApiError) {
                delay(RETRY_MS.first())
            }
        }
    }

    // ---- writing

    /** Ticks [todo] done; returns the change's id. */
    fun complete(todo: Todo) = submit(listOf(TodoOps.complete(todo.id)), "Done: ${loggedTitle(todo)}")

    fun reopen(todo: Todo) = submit(listOf(TodoOps.reopen(todo.id)), "Reopened: ${loggedTitle(todo)}")

    /** How a change summary names [todo]: the summary is stored in the clear, so an encrypted todo is its placeholder. */
    internal fun loggedTitle(todo: Todo) =
        if (TodoRows.rowOf(todo, _state.value).encrypted) ENCRYPTED_TITLE else todo.title

    /**
     * What a press on a todo's circle does, wherever the circle is (a row, the sheet, a subtask), as in the
     * web and iPhone apps: an open todo is ticked and stays drawn done where it is for the tick grace, a closed
     * one is reopened. A second press during the grace takes the tick back: a reopen, or for a repeating todo,
     * which the tick moved to its next day, the tick's undo.
     */
    fun pressTick(todo: Todo): TickPress {
        val held = _state.value.ticked[todo.id]
        if (held != null) {
            _state.update { it.copy(ticked = it.ticked - todo.id) }
            restartGrace()
            if (todo.repeat != null) {
                scope.launch { undo(held.changeId) }
                return TickPress.Undone
            }
        }
        if (TodoRows.rowOf(todo, _state.value).done) {
            reopen(todo)
            return TickPress.Reopened
        }
        val changeId = complete(todo)
        _state.update { it.copy(ticked = it.ticked + (todo.id to TickedRow(changeId, todo.whenDay?.date))) }
        restartGrace()
        return TickPress.Done(changeId)
    }

    /**
     * Takes back the change [changeId]: one still waiting on the phone leaves the queue, one the server applied
     * is undone there. A refusal (something changed since) is answered, and unless [say] is off, said as a notice.
     */
    suspend fun undo(
        changeId: String,
        say: Boolean = true,
    ): ApiError? {
        if (withdraw(changeId)) return null
        // Being sent right now: wait for that send to end, then decide again.
        sending.withLock { }
        if (withdraw(changeId)) return null
        try {
            val answer = remote.undo(changeId, newId())
            val ops = synchronized(guard) { recent[changeId] }.orEmpty()
            val made = ops.filter { it.text("op") == "todo.create" }.mapNotNull { it.text("id") }.toSet()
            val touched = ops.mapNotNull { it.text("todo") }.toSet()
            _state.update {
                val fresh = it.with(answer.todos)
                fresh.copy(
                    drawn = it.drawn.filterNot { d -> d.changeId == changeId },
                    ticked = it.ticked - touched,
                    // Its rows go now, also while a tick keeps the page from moving.
                    pages = fresh.pages.mapValues { (_, p) -> p.without(made) },
                )
            }
            readAgain()
        } catch (e: ApiError) {
            if (say) _state.update { it.copy(notice = e.userMessage) }
            return e
        }
        return null
    }

    /** Takes a change that has not reached the server out of the queue; false when it is not waiting there. */
    private suspend fun withdraw(changeId: String): Boolean {
        val (change, left) =
            synchronized(guard) {
                val change = outbox.firstOrNull { it.changeId == changeId } ?: return false
                if (sending.isLocked && outbox.first() == change) return false
                outbox.remove(change)
                change to outbox.size
            }
        val ids = change.ops.mapNotNull { it.text("todo") }.toSet()
        _state.update {
            it.copy(
                queued = left,
                drawn = it.drawn.filterNot { d -> d.changeId == changeId },
                ticked = it.ticked - ids,
            )
        }
        persist()
        return true
    }

    private fun restartGrace() {
        synchronized(guard) {
            graceJob?.cancel()
            graceJob =
                scope.launch {
                    delay(TICK_GRACE_MS)
                    synchronized(guard) { graceJob = null }
                    showHeld()
                }
        }
    }

    /** Ends the tick grace at once: the page it was on is left. */
    fun endTickGrace() {
        synchronized(guard) {
            val running = graceJob ?: return
            running.cancel()
            graceJob = null
        }
        showHeld()
    }

    private fun showHeld() {
        val reads =
            synchronized(guard) {
                heldReads.values.toList().also { heldReads.clear() }
            }
        reads.forEach { it() }
        _state.update { it.copy(ticked = emptyMap(), graceEnds = it.graceEnds + 1) }
    }

    /** This state with the server's newer copies of [todos] wherever one of them is shown. */
    private fun TodosState.with(todos: List<Todo>): TodosState {
        if (todos.isEmpty()) return this
        val fresh = todos.associateBy { it.id }

        // The answer to a change leaves descriptions out: the one that was read stays until the next read.
        fun Todo.fresh() =
            fresh[id]?.let {
                it.copy(
                    context = context,
                    foldedIds = foldedIds,
                    body = it.body ?: body,
                    sealedBody = it.sealedBody ?: sealedBody.takeIf { _ -> it.sealedTitle != null },
                )
            } ?: this
        return copy(
            newer =
                (newer + fresh)
                    .entries
                    .toList()
                    .takeLast(NEWER)
                    .associate { it.toPair() },
            pages = pages.mapValues { (_, page) -> page.copy(todos = page.todos.map { it.fresh() }) },
            desk = desk?.let { d -> d.copy(todos = d.todos + fresh) },
            details =
                details.mapValues { (_, d) ->
                    d.copy(todo = d.todo.fresh(), children = d.children?.map { it.fresh() })
                },
        )
    }

    private fun TodoPage.without(ids: Set<String>): TodoPage {
        val gone = todos.count { it.id in ids }
        return if (gone == 0) this else copy(todos = todos.filterNot { it.id in ids }, total = total - gone)
    }

    /** Renames [todo]; an encrypted one's new title is sealed, and one this phone cannot open is left alone. */
    fun rename(
        todo: Todo,
        title: String,
    ) {
        val row = TodoRows.rowOf(todo, _state.value)
        val text = title.trim()
        if (text.isEmpty() || text == row.title || row.locked) return
        if (!row.encrypted) {
            submit(listOf(TodoOps.update(todo.id, buildJsonObject { put("title", text) })), "Renamed")
            return
        }
        val sealed = key.value?.sealField("title", text) ?: return
        submit(
            listOf(TodoOps.update(todo.id, buildJsonObject { put("sealed_title", sealed) })),
            "Renamed",
            words = mapOf(sealed to text),
        )
    }

    /** Reads [text] as the server will create it, so the screen can show what a line means before it is sent. */
    suspend fun preview(
        text: String,
        listId: String?,
    ): TodoParseAnswer? =
        try {
            remote.parse(text, listId)
        } catch (e: ApiError) {
            null
        }

    /**
     * Adds a todo from a typed line, in [listId] when given and under [parentId] for a subtask. The line is
     * read by the server when it can be reached, and created with its title as typed when it cannot.
     */
    suspend fun add(
        text: String,
        listId: String?,
        parentId: String?,
        pageKey: String?,
        reading: TodoParseAnswer? = null,
        encrypt: Boolean = false,
    ) {
        val line = text.trim()
        if (line.isEmpty()) return
        if (encrypt) return addEncrypted(line, listId, parentId, pageKey)
        val id = newId()
        val answer = reading ?: withTimeoutOrNull(PARSE_WAIT_MS) { preview(line, listId) }
        val base =
            answer?.createOp ?: buildJsonObject {
                put("op", "todo.create")
                put("title", line)
            }
        val op =
            JsonObject(
                base +
                    buildMap {
                        put("id", JsonPrimitive(id))
                        listId?.let { put("list", JsonPrimitive(it)) }
                        parentId?.let { put("parent", JsonPrimitive(it)) }
                    },
            )
        submit(listOf(op), "Added: ${op.text("title")}", pageKey)
    }

    /**
     * Adds [line] as an encrypted todo: its words go only as an envelope, so the line is not sent to the server's
     * reader first and is taken as typed. The server keeps it in a personal list or refuses it.
     */
    private fun addEncrypted(
        line: String,
        listId: String?,
        parentId: String?,
        pageKey: String?,
    ) {
        val sealed = key.value?.sealField("title", line) ?: return
        val id = newId()
        val op =
            buildJsonObject {
                put("op", "todo.create")
                put("id", id)
                put("title", ENCRYPTED_TITLE)
                put("sealed_title", sealed)
                listId?.let { put("list", it) }
                parentId?.let { put("parent", it) }
            }
        submit(listOf(op), "Added: $ENCRYPTED_TITLE", pageKey, words = mapOf(sealed to line))
    }

    /**
     * Encrypts [todo] ([on]) or stores its words back in the clear, carrying the description along. Returns the
     * change, which a notice offers to undo, or null when this phone cannot do it: no key, or a title or
     * description it does not have in hand, which the server would store as empty.
     */
    fun setEncrypted(
        todo: Todo,
        on: Boolean,
    ): String? {
        val row = TodoRows.rowOf(todo, _state.value)
        val held = key.value ?: return null
        if (row.encrypted == on || row.locked) return null
        val body = TodoRows.bodyOf(todo, _state.value) ?: return null
        val text = body.takeIf { it.isNotBlank() }
        val words = HashMap<String, String>()

        fun seal(
            field: String,
            value: String,
        ) = held.sealField(field, value).also { words[it] = value }
        val op =
            buildJsonObject {
                put("todo", todo.id)
                if (on) {
                    put("op", "todo.encrypt")
                    put("sealed_title", seal("title", row.title))
                    text?.let { put("sealed_body", seal("body", it)) }
                } else {
                    put("op", "todo.decrypt")
                    put("title", row.title)
                    text?.let { put("body", it) }
                }
            }
        return submit(listOf(op), if (on) "Encrypted" else "Decrypted", words = words)
    }

    /** [state] with every envelope it shows opened, as far as [held] opens them. */
    private fun opened(
        state: TodosState,
        held: E2EKey? = key.value,
    ): TodosState {
        if (held == null) return state
        val wanted = HashMap<String, String>()

        fun want(todo: Todo) {
            todo.sealedTitle?.let { wanted[it] = "title" }
            todo.sealedBody?.let { wanted[it] = "body" }
            todo.parent?.sealedTitle?.let { wanted[it] = "title" }
        }
        state.pages.values.forEach { it.todos.forEach(::want) }
        state.desk
            ?.todos
            ?.values
            ?.forEach(::want)
        state.drawn.forEach { change ->
            change.ops.forEach { op ->
                val fields = op["set"] as? JsonObject ?: op
                fields.text("sealed_title")?.let { wanted[it] = "title" }
                fields.text("sealed_body")?.let { wanted[it] = "body" }
                op.text("sealed")?.let { wanted[it] = "body" }
            }
        }
        state.unsaved.values.forEach { kept -> kept.op.text("sealed")?.let { wanted[it] = "body" } }
        state.details.values.forEach { detail ->
            want(detail.todo)
            detail.children?.forEach(::want)
        }
        val fresh =
            wanted
                .filterKeys { it !in state.opened }
                .mapNotNull { (envelope, field) -> held.openField(field, envelope)?.let { envelope to it } }
        return if (fresh.isEmpty()) state else state.copy(opened = state.opened + fresh)
    }

    /** Opens the envelopes of [todos], which were read past the pages of this store. */
    internal fun reveal(todos: Collection<Todo>) {
        val held = key.value ?: return
        val words =
            todos
                .flatMap { listOfNotNull(it.sealedTitle, it.parent?.sealedTitle) }
                .mapNotNull { envelope -> held.openField("title", envelope)?.let { envelope to it } }
        if (words.isNotEmpty()) _state.update { it.copy(opened = it.opened + words) }
    }

    /** What became of the change [changeId], as soon as that is known. */
    suspend fun settle(changeId: String): Settled =
        withTimeoutOrNull(SETTLE_WAIT_MS) { settled.mapNotNull { it[changeId] }.first() } ?: Settled.Waiting

    private fun ended(
        changeId: String,
        how: Settled,
    ) = settled.update {
        (it + (changeId to how))
            .entries
            .toList()
            .takeLast(RECENT)
            .associate { e -> e.toPair() }
    }

    internal suspend fun compose(
        text: String,
        list: String?,
    ) = remote.compose(text, list)

    /** [value] as an envelope of the person's key; null while this phone does not hold it. */
    internal fun seal(
        field: String,
        value: String,
    ): String? = key.value?.sealField(field, value)

    /** Brings a file to the server for an op that names it; null when it did not get there. */
    suspend fun upload(
        bytes: ByteArray,
        contentType: String,
    ): TodoBlob? =
        try {
            remote.putBlob(bytes, contentType)
        } catch (e: ApiError) {
            null
        }

    fun noticeShown() = _state.update { it.copy(notice = null) }

    /** The add line has taken [TodosState.refusedLine] over. */
    fun refusedLineTaken() = _state.update { it.copy(refusedLine = null) }

    /**
     * Queues [ops], one change of the person's, and returns its id, which [undo] takes back. The one way a write
     * leaves this phone: drawn at once over every page, the desk and the sheets ([TodosState.latest]), kept across
     * restarts, sent in order, and repeated until the server has answered. A refusal takes the drawing back and says
     * why in [TodosState.notice].
     *
     * [summary] is what the server's log calls it, in the clear: never the words of an encrypted todo. [pageKey] is
     * the page an added todo is drawn on. [words] are the plain words of the envelopes in [ops], kept in memory only.
     */
    internal fun submit(
        ops: List<JsonObject>,
        summary: String,
        pageKey: String? = null,
        words: Map<String, String> = emptyMap(),
    ): String {
        val change = QueuedChange(newId(), ops, summary)
        val queued =
            synchronized(guard) {
                outbox.addLast(change)
                recent[change.changeId] = ops
                if (recent.size > RECENT) recent.remove(recent.keys.first())
                outbox.size
            }
        _state.update {
            it.copy(
                queued = queued,
                drawn = it.drawn + DrawnChange(change.changeId, ops, pageKey),
                opened = it.opened + words,
            )
        }
        scope.launch {
            persist()
            drain()
        }
        return change.changeId
    }

    private suspend fun restore() {
        val kept = withContext(io) { files.read(OUTBOX_DOC, OutboxFile.serializer()) }
        val orders = withContext(io) { files.read(ORDERS_DOC, ORDERS) }.orEmpty()
        val unsaved = withContext(io) { files.read(UNSAVED_DOC, UNSAVED) }.orEmpty()
        val cachedMe = withContext(io) { cache.read(ME_DOC, TodosMe.serializer()) }
        // A change queued before the file was read stays behind the ones that were already waiting.
        val queued =
            synchronized(guard) {
                val added = outbox.toList()
                outbox.clear()
                kept?.changes?.let(outbox::addAll)
                outbox.addAll(added)
                outbox.size
            }
        restored = true
        _state.update { s ->
            val here = s.drawn.map { it.changeId }.toSet()
            val waiting = kept?.changes.orEmpty().filter { it.changeId !in here }
            opened(
                s.copy(
                    me = s.me ?: cachedMe,
                    queued = queued,
                    orders = orders + s.orders,
                    unsaved = unsaved + s.unsaved,
                    drawn = waiting.map { DrawnChange(it.changeId, it.ops) } + s.drawn,
                ),
            )
        }
    }

    private suspend fun persist() {
        val snapshot = synchronized(guard) { outbox.toList() }
        withContext(io) {
            if (snapshot.isEmpty()) {
                files.delete(
                    OUTBOX_DOC,
                )
            } else {
                files.write(OUTBOX_DOC, OutboxFile.serializer(), OutboxFile(1, snapshot))
            }
        }
    }

    private suspend fun persistUnsaved() =
        withContext(io) {
            val kept = _state.value.unsaved
            if (kept.isEmpty()) files.delete(UNSAVED_DOC) else files.write(UNSAVED_DOC, UNSAVED, kept)
        }

    /** The person decided about the description of [todo] that was refused; it is forgotten here. */
    internal fun forgetUnsaved(todo: String) {
        _state.update { it.copy(unsaved = it.unsaved - todo) }
        scope.launch { persistUnsaved() }
    }

    /** What stood in the way of a newer description ([makeRoomForBody]). */
    internal sealed interface WaitingBody {
        data object None : WaitingBody

        /** With the server right now. */
        data object Sending : WaitingBody

        /** It waited on this phone and is out of the queue. */
        data class Taken(
            val op: JsonObject,
        ) : WaitingBody
    }

    /** Takes a change of the description of [todo] that still waits here out of the queue, for a newer text. */
    internal fun makeRoomForBody(todo: String): WaitingBody {
        val change =
            synchronized(guard) {
                val waiting =
                    outbox.firstOrNull { it.ops.size == 1 && it.ops[0].writesBodyOf(todo) } ?: return WaitingBody.None
                if (sending.isLocked && waiting == outbox.first()) return WaitingBody.Sending
                outbox.remove(waiting)
                waiting
            }
        _state.update { it.copy(drawn = it.drawn.filterNot { d -> d.changeId == change.changeId }) }
        return WaitingBody.Taken(change.ops[0])
    }

    private fun JsonObject.writesBodyOf(todo: String) = text("op") == "todo.body" && text("todo") == todo

    /** Sends what waits, in order, until it is empty or the server cannot be reached. */
    suspend fun drain() {
        if (!restored) return
        var sent = false
        sending.withLock {
            while (true) {
                val next = synchronized(guard) { outbox.firstOrNull() } ?: break
                try {
                    val answer = remote.apply(TodoChangeRequest(next.changeId, next.ops, next.summary))
                    accepted(next, answer.todos)
                    ended(next.changeId, Settled.Taken(answer))
                    sent = true
                } catch (e: ApiError) {
                    when {
                        e.isTransient -> {
                            scheduleRetry()
                            return
                        }
                        e.isAuthenticationFailure -> return
                        (e as? ApiError.Detail)?.code == "change_id_taken" -> {
                            accepted(next)
                            ended(next.changeId, Settled.Taken(null))
                        }
                        else -> {
                            refused(next, e.userMessage, (e as? ApiError.Detail)?.code)
                            ended(next.changeId, Settled.Refused(e.userMessage))
                        }
                    }
                    sent = true
                }
            }
            retryAttempt = 0
        }
        if (!sent) return
        val seen =
            _state.value.drawn
                .filter { it.applied }
                .map { it.changeId }
                .toSet()
        readAgain()
        // A read that began after the server took a change shows it; only then does its drawing go.
        val page = openPage?.let { _state.value.pages[it] }
        if (page?.failed == true) return
        val settle = { _state.update { it.copy(drawn = it.drawn.filterNot { d -> d.changeId in seen }) } }
        val held =
            synchronized(guard) {
                val waits = graceJob != null
                if (waits) heldReads["drawn:${seen.firstOrNull()}"] = settle
                waits
            }
        if (!held) settle()
    }

    private suspend fun accepted(
        change: QueuedChange,
        todos: List<Todo> = emptyList(),
    ) {
        val left = synchronized(guard) { outbox.remove(change).let { outbox.size } }
        // The answer carries no description, so one that was changed stays drawn from the change.
        val written =
            change.ops
                .filter { it.text("op") in WRITES_BODY }
                .mapNotNull { it.text("todo") }
                .toSet()
        val answered = todos.map { it.id }.toSet() - written
        _state.update { s ->
            opened(
                s.with(todos).copy(
                    queued = left,
                    drawn =
                        s.drawn.map {
                            if (it.changeId == change.changeId) it.copy(applied = true, answered = answered) else it
                        },
                ),
            )
        }
        persist()
    }

    /** The server will never take [change]: what was drawn from it goes, and the person is told why. */
    private suspend fun refused(
        change: QueuedChange,
        words: String,
        code: String?,
    ) {
        val left = synchronized(guard) { outbox.remove(change).let { outbox.size } }
        val ids =
            change.ops
                .mapNotNull {
                    it.text("todo")
                        ?: it.text("id")
                }.toSet()
        val bodies =
            change.ops
                .filter { it.text("op") == "todo.body" }
                .associate { it.text("todo").orEmpty() to UnsavedBody(it, code == "conflict") }
        _state.update {
            it.copy(
                queued = left,
                drawn = it.drawn.filterNot { d -> d.changeId == change.changeId },
                refusedLine =
                    change.ops
                        .firstOrNull { op -> op.text("op") == "todo.create" && "sealed_title" !in op }
                        ?.text("title") ?: it.refusedLine,
                ticked = it.ticked - ids,
                unsaved = it.unsaved + bodies,
                // The todo itself says so, with the words that wait there.
                notice = if (bodies.isEmpty()) words else it.notice,
            )
        }
        persist()
        if (bodies.isNotEmpty()) persistUnsaved()
    }

    private fun scheduleRetry() {
        if (retryJob?.isActive == true) return
        val wait = RETRY_MS[minOf(retryAttempt, RETRY_MS.lastIndex)]
        retryAttempt++
        retryJob =
            scope.launch {
                delay(wait)
                drain()
            }
    }

    companion object {
        /**
         * How long the rows on screen hold still after the last tick: a ticked todo stays where it was, drawn
         * done, so the next tap lands on the row it was aimed at. Every further press starts the wait again.
         */
        const val TICK_GRACE_MS = 3_000L

        /** The title the server keeps for an encrypted todo, and the one a change summary names it by. */
        const val ENCRYPTED_TITLE = "Encrypted todo"
        private const val RECENT = 60
        private const val NEWER = 200
        private const val SETTLE_WAIT_MS = 5_000L
        private const val ORDERS_DOC = "todos-orders"
        private val ORDERS = MapSerializer(String.serializer(), PageOrder.serializer())
        private const val OUTBOX_DOC = "todos-outbox"
        private const val UNSAVED_DOC = "todos-unsaved"
        private val UNSAVED = MapSerializer(String.serializer(), UnsavedBody.serializer())
        private val WRITES_BODY = setOf("todo.body", "todo.encrypt", "todo.decrypt")
        private const val ME_DOC = "todos-me"
        private const val FEED_WAIT_SECONDS = 25
        private const val IDLE_PAUSE_MS = 2_000L
        private const val PARSE_WAIT_MS = 4_000L
        private val RETRY_MS = listOf(3_000L, 10_000L, 30_000L, 60_000L)

        fun pageDoc(key: String) =
            "todos-page-" +
                if (key.startsWith("q/")) "q-" + key.hashCode().toUInt().toString(16) else key.replace('/', '-')
    }
}
