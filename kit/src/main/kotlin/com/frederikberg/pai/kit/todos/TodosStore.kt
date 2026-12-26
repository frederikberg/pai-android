package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.contract.TodoChangeRequest
import com.frederikberg.pai.contract.TodoDetail
import com.frederikberg.pai.contract.TodoEventsAnswer
import com.frederikberg.pai.contract.TodoParseAnswer
import com.frederikberg.pai.contract.TodoParseRequest
import com.frederikberg.pai.contract.TodoQueryAnswer
import com.frederikberg.pai.contract.TodoQueryRequest
import com.frederikberg.pai.contract.TodoStatus
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.api.applyTodoChange
import com.frederikberg.pai.kit.api.getTodo
import com.frederikberg.pai.kit.api.getTodoEvents
import com.frederikberg.pai.kit.api.getTodosMe
import com.frederikberg.pai.kit.api.parseTodo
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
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

    suspend fun runView(id: String): TodoQueryAnswer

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

    override suspend fun runView(id: String) = api.runTodoView(id)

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
    val id: String,
    val title: String,
    val listId: String?,
    val parentId: String?,
    /** The page it was added on, which draws it until a read of that page holds it. */
    val pageKey: String?,
    val encrypted: Boolean = false,
)

/** A todo ticked during the tick grace: the change that ticked it, and the day it had then. */
data class TickedRow(
    val changeId: String,
    val day: String?,
)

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

/** A page's rows as the server last answered. */
data class TodoPage(
    val todos: List<Todo> = emptyList(),
    val groups: List<com.frederikberg.pai.contract.TodoQueryGroup> = emptyList(),
    val total: Int = 0,
    val more: Boolean = false,
    val loaded: Boolean = false,
    val failed: Boolean = false,
)

data class TodosState(
    val me: TodosMe? = null,
    val meFailed: Boolean = false,
    val pages: Map<String, TodoPage> = emptyMap(),
    val details: Map<String, TodoDetail> = emptyMap(),
    val detailFailed: Set<String> = emptySet(),
    /** What the person did locally, by todo id, until the server's own copy says the same. */
    val status: Map<String, TodoStatus> = emptyMap(),
    val titles: Map<String, String> = emptyMap(),
    val pending: List<PendingTodo> = emptyList(),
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
    /** Todos the person encrypted (true) or decrypted (false) here, until the server's copy says the same. */
    val sealing: Map<String, Boolean> = emptyMap(),
)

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
    private val newId: () -> String = { UUID.randomUUID().toString() },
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
    private var retryAttempt = 0
    private var retryJob: Job? = null

    @Volatile private var restored = false

    /** Reads that arrived during the tick grace and would move rows on screen, the newest per source. */
    private val heldReads = LinkedHashMap<String, () -> Unit>()

    @Volatile private var graceJob: Job? = null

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
        val page = TodoPage(kept.todos, kept.groups, kept.total, kept.nextCursor != null, loaded = true)
        _state.update { if (it.pages[key]?.loaded == true) it else opened(it.copy(pages = it.pages + (key to page))) }
    }

    /** Reads the page [key] (`l/<list id>` or `v/<view id>`); a failed read keeps what the page showed. */
    suspend fun load(key: String) {
        try {
            val answer = answerOf(key)
            val page = TodoPage(answer.todos, answer.groups, answer.total, answer.nextCursor != null, loaded = true)
            val shown = _state.value.pages[key]?.takeIf { it.loaded }
            if (shown != null && graceJob != null) {
                // The rows stay where they are; their words and dates are the answer's already.
                val fresh = answer.todos.associateBy { it.id }
                _state.update {
                    opened(
                        it.copy(
                            pages =
                                it.pages + (key to shown.copy(todos = shown.todos.map { t -> fresh[t.id] ?: t })),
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

    private suspend fun answerOf(key: String): TodoQueryAnswer {
        val me = _state.value.me
        return when {
            key.startsWith("l/") ->
                remote.query(TodoQueryRequest(q = "list:${key.removePrefix("l/")}", group = "none", tree = "fold"))
            key.startsWith("v/") -> {
                val id = key.removePrefix("v/")
                if (me?.views?.none { it.id == id } == true) throw ApiError.Http(404, "Not Found")
                remote.runView(id)
            }
            else -> throw ApiError.Http(404, "Not Found")
        }
    }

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
    fun complete(todo: Todo) = change(todo.id, TodoStatus.Done, "todo.complete", "Done: ${loggedTitle(todo)}")

    fun reopen(todo: Todo) = change(todo.id, TodoStatus.Open, "todo.reopen", "Reopened: ${loggedTitle(todo)}")

    /** How a change summary names [todo]: the summary is stored in the clear, so an encrypted todo is its placeholder. */
    private fun loggedTitle(todo: Todo) =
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
            if (todo.repeat != null && todo.status.isOpen) {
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
     * is undone there. A refusal (something changed since) is said as a notice.
     */
    suspend fun undo(changeId: String) {
        if (withdraw(changeId)) return
        // Being sent right now: wait for that send to end, then decide again.
        sending.withLock { }
        if (withdraw(changeId)) return
        try {
            remote.undo(changeId, newId())
            readAgain()
        } catch (e: ApiError) {
            _state.update { it.copy(notice = e.userMessage) }
        }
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
        val ids = change.ops.mapNotNull { (it["todo"] as? JsonPrimitive)?.content }.toSet()
        _state.update { it.copy(queued = left, status = it.status - ids, sealing = it.sealing - ids) }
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

    private fun change(
        id: String,
        status: TodoStatus,
        op: String,
        summary: String,
    ): String {
        _state.update { it.copy(status = it.status + (id to status)) }
        return enqueue(
            listOf(
                buildJsonObject {
                    put("op", op)
                    put("todo", id)
                },
            ),
            summary,
        )
    }

    /** Renames [todo]; an encrypted one's new title is sealed, and one this phone cannot open is left alone. */
    fun rename(
        todo: Todo,
        title: String,
    ) {
        val row = TodoRows.rowOf(todo, _state.value)
        val text = title.trim()
        if (text.isEmpty() || text == row.title || row.locked) return
        val set =
            if (row.encrypted) {
                val sealed = key.value?.sealField("title", text) ?: return
                buildJsonObject { put("sealed_title", sealed) }
            } else {
                buildJsonObject { put("title", text) }
            }
        _state.update { it.copy(titles = it.titles + (todo.id to text)) }
        enqueue(
            listOf(
                buildJsonObject {
                    put("op", "todo.update")
                    put("todo", todo.id)
                    put("set", set)
                },
            ),
            "Renamed",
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
        val shown = answer?.title?.takeIf { it.isNotBlank() } ?: line
        _state.update { it.copy(pending = it.pending + PendingTodo(id, shown, listId, parentId, pageKey)) }
        enqueue(listOf(op), "Added: $shown")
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
        _state.update {
            it.copy(pending = it.pending + PendingTodo(id, line, listId, parentId, pageKey, encrypted = true))
        }
        enqueue(listOf(op), "Added: $ENCRYPTED_TITLE")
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
        val op =
            buildJsonObject {
                put("todo", todo.id)
                if (on) {
                    put("op", "todo.encrypt")
                    put("sealed_title", held.sealField("title", row.title))
                    text?.let { put("sealed_body", held.sealField("body", it)) }
                } else {
                    put("op", "todo.decrypt")
                    put("title", row.title)
                    text?.let { put("body", it) }
                }
            }
        // The words stay drawn from what this phone knows while the change travels.
        _state.update { it.copy(sealing = it.sealing + (todo.id to on), titles = it.titles + (todo.id to row.title)) }
        return enqueue(listOf(op), if (on) "Encrypted" else "Decrypted")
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

    fun noticeShown() = _state.update { it.copy(notice = null) }

    /**
     * Queues [ops], one change of the person's, and returns its id, which [undo] takes back. The one way a write
     * leaves this phone: it is kept across restarts, sent in order, and repeated until the server has answered.
     * [summary] is what the server's log calls it.
     */
    internal fun submit(
        ops: List<JsonObject>,
        summary: String,
    ): String = enqueue(ops, summary)

    private fun enqueue(
        ops: List<JsonObject>,
        summary: String,
    ): String {
        val change = QueuedChange(newId(), ops, summary)
        val queued =
            synchronized(guard) {
                outbox.addLast(change)
                outbox.size
            }
        _state.update { it.copy(queued = queued) }
        scope.launch {
            persist()
            drain()
        }
        return change.changeId
    }

    private suspend fun restore() {
        val kept = withContext(io) { files.read(OUTBOX_DOC, OutboxFile.serializer()) }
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
        _state.update { it.copy(me = it.me ?: cachedMe, queued = queued) }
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

    /** Sends what waits, in order, until it is empty or the server cannot be reached. */
    suspend fun drain() {
        if (!restored) return
        var sent = false
        sending.withLock {
            while (true) {
                val next = synchronized(guard) { outbox.firstOrNull() } ?: break
                try {
                    remote.apply(TodoChangeRequest(next.changeId, next.ops, next.summary))
                    accepted(next)
                    sent = true
                } catch (e: ApiError) {
                    when {
                        e.isTransient -> {
                            scheduleRetry()
                            return
                        }
                        e.isAuthenticationFailure -> return
                        (e as? ApiError.Detail)?.code == "change_id_taken" -> accepted(next)
                        else -> refused(next, e.userMessage)
                    }
                    sent = true
                }
            }
            retryAttempt = 0
        }
        if (!sent) return
        readAgain()
        // The server's copy is the truth once the page was read after the last change; until then what
        // the person did stays drawn.
        val page = openPage?.let { _state.value.pages[it] }
        if (synchronized(guard) { outbox.isEmpty() } && (page == null || !page.failed)) {
            _state.update {
                it.copy(status = emptyMap(), titles = emptyMap(), pending = emptyList(), sealing = emptyMap())
            }
        }
    }

    private suspend fun accepted(change: QueuedChange) {
        val left = synchronized(guard) { outbox.remove(change).let { outbox.size } }
        _state.update { it.copy(queued = left) }
        persist()
    }

    /** The server will never take [change]: what was drawn from it goes, and the person is told why. */
    private suspend fun refused(
        change: QueuedChange,
        words: String,
    ) {
        val left = synchronized(guard) { outbox.remove(change).let { outbox.size } }
        val ids =
            change.ops
                .mapNotNull {
                    (it["todo"] as? JsonPrimitive)?.content
                        ?: (it["id"] as? JsonPrimitive)?.content
                }.toSet()
        _state.update {
            it.copy(
                queued = left,
                status = it.status - ids,
                titles = it.titles - ids,
                sealing = it.sealing - ids,
                pending = it.pending.filterNot { p -> p.id in ids },
                ticked = it.ticked - ids,
                notice = words,
            )
        }
        persist()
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
        private const val OUTBOX_DOC = "todos-outbox"
        private const val ME_DOC = "todos-me"
        private const val FEED_WAIT_SECONDS = 25
        private const val IDLE_PAUSE_MS = 2_000L
        private const val PARSE_WAIT_MS = 4_000L
        private val RETRY_MS = listOf(3_000L, 10_000L, 30_000L, 60_000L)

        fun pageDoc(key: String) = "todos-page-" + key.replace('/', '-')
    }
}
