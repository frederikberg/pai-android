package com.frederikberg.pai.todos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoParseAnswer
import com.frederikberg.pai.contract.TodoParseToken
import com.frederikberg.pai.kit.nav.TodoDoor
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.TickPress
import com.frederikberg.pai.kit.todos.TodoPage
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/**
 * The Todos screens of [connection]: the browse list when [pageKey] is null, else one view (`v/<id>`)
 * or list (`l/<id>`), with the todo numbered [todo] opened over it.
 */
@Composable
fun TodosRoute(
    graph: AppGraph,
    connection: Connection,
    pageKey: String?,
    todo: Int?,
    onOpenPage: (String) -> Unit,
    onBack: () -> Unit,
    onOpenEncryption: () -> Unit = {},
    onOpenCalendar: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") door: TodoDoor? = null,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val state by store.state.collectAsState()
    var openRef by rememberSaveable { mutableStateOf(todo?.toString()) }
    DisposableEffect(store, pageKey) {
        store.watch(pageKey, openRef)
        onDispose {
            // Leaving the page ends the tick grace: its ticked rows go at once.
            store.endTickGrace()
            store.unwatch()
        }
    }
    LaunchedEffect(openRef) { store.showTodo(openRef) }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            graph.notices.show(it)
            store.noticeShown()
        }
    }
    val scope = rememberCoroutineScope()
    // A write outlives the screen: an add still waits for the server's reading of its line when the person
    // leaves, and the notice's Undo is tapped after leaving. Both run on the app's scope so neither is lost.
    val doneWords = stringResource(R.string.todos_marked_done)
    val undoWords = stringResource(R.string.todos_undo)
    val encryptedWords = stringResource(R.string.e2e_encrypted_notice)
    val decryptedWords = stringResource(R.string.e2e_decrypted_notice)

    val haptics = LocalHapticFeedback.current

    fun tick(item: Todo): TickPress {
        val press = store.pressTick(item)
        if (press is TickPress.Done) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            graph.notices.show(doneWords, undoWords) { graph.appScope.launch { store.undo(press.changeId) } }
        }
        return press
    }

    val me = state.me
    val listsById = me?.lists.orEmpty().associateBy { it.id }
    val today = remember(me?.prefs?.timezone) { todayIn(me?.prefs?.timezone) }
    val page = pageKey?.let { state.pages[it] } ?: TodoPage()
    val list = pageKey?.takeIf { it.startsWith("l/") }?.let { listsById[it.removePrefix("l/")] }
    val title =
        when {
            pageKey == null -> stringResource(R.string.app_todos)
            pageKey.startsWith("l/") -> list?.name ?: stringResource(R.string.app_todos)
            else -> me?.views?.firstOrNull { "v/${it.id}" == pageKey }?.name ?: stringResource(R.string.app_todos)
        }

    var draft by rememberSaveable { mutableStateOf("") }
    var subDraft by rememberSaveable(openRef) { mutableStateOf("") }
    val addList = list?.id ?: me?.prefs?.defaultListId

    // Encrypted todos live only in the person's own personal lists, written with the key this phone holds.
    fun encryptable(listId: String?) =
        state.keyOnPhone && listsById[listId]?.let { it.kind == "personal" && it.canWrite } == true
    val prefs = remember(graph) { graph.prefs("todos") }
    var encryptChoice by remember { mutableStateOf(prefs.getBoolean(ENCRYPT_NEW_PREF, false)) }

    fun toggleEncryptNew() {
        encryptChoice = !encryptChoice
        prefs.edit().putBoolean(ENCRYPT_NEW_PREF, encryptChoice).apply()
    }
    val encryptNew = if (encryptable(addList)) encryptChoice else null
    val sheetParent = openRef?.let { state.details[it]?.todo }
    val encryptSub = if (sheetParent != null && encryptable(sheetParent.listId)) encryptChoice else null
    // An encrypted line is never sent to the server's reader.
    val line = Preview(store, if (encryptNew == true) "" else draft, addList)
    val subLine = Preview(store, if (encryptSub == true) "" else subDraft, null)

    if (pageKey == null) {
        TodosBrowseScreen(
            state,
            onOpenPage,
            onRetry = { scope.launch { store.loadMe() } },
            onBack = onBack,
            onOpenCalendar = onOpenCalendar,
        )
    } else if (me != null &&
        list == null &&
        pageKey.startsWith("l/") ||
        pageKey.startsWith("v/") &&
        me?.views?.none { "v/${it.id}" == pageKey } == true
    ) {
        TodosPageMissing(title, onBack)
    } else {
        val writable = me?.lists.orEmpty().any { it.canWrite }
        TodosPageScreen(
            ui =
                TodosPageUi(
                    title = title,
                    sections = TodoRows.sections(page, state, pageKey),
                    loaded = page.loaded,
                    failed = page.failed,
                    hidden = if (page.more) (page.total - page.todos.size).coerceAtLeast(1) else 0,
                    queued = state.queued,
                    canAdd = if (list != null) list.canWrite else writable && me != null,
                    readOnlyList = list != null && !list.canWrite,
                    encryptNew = encryptNew,
                ),
            today = today,
            draft = draft,
            chips = line.chips,
            canTick = { row: TodoRow -> listsById[row.todo.listId]?.canChange == true },
            onDraft = { draft = it },
            onAdd = {
                val encrypt = encryptNew == true
                graph.appScope.launch { store.add(draft, list?.id, null, pageKey, line.reading, encrypt) }
                draft = ""
            },
            onTick = { tick(it.todo) },
            onOpen = { openRef = it.todo.number?.toString() ?: it.todo.id },
            onRetry = { scope.launch { store.load(pageKey) } },
            onBack = onBack,
            onEncryptNew = ::toggleEncryptNew,
        )
    }

    openRef?.let { ref ->
        TodoSheet(
            state = state,
            ref = ref,
            listName = { listsById[it.listId]?.name },
            canWrite = { listsById[it.listId]?.canWrite == true },
            canChange = { listsById[it.listId]?.canChange == true },
            today = today,
            draft = subDraft,
            chips = subLine.chips,
            onDraft = { subDraft = it },
            onAddSubtask = { parent ->
                val encrypt = encryptSub == true
                graph.appScope.launch { store.add(subDraft, parent.listId, parent.id, null, subLine.reading, encrypt) }
                subDraft = ""
            },
            onTick = { item ->
                // A tick closes the todo's sheet, back to the page, where its row stays drawn done for the grace.
                val ownTodo = state.details[ref]?.todo?.id == item.id
                if (tick(item) is TickPress.Done && ownTodo) openRef = null
            },
            onRename = store::rename,
            onOpenChild = { openRef = it.number?.toString() ?: it.id },
            onDismiss = { openRef = null },
            encryptable = { listsById[it.listId]?.let { l -> l.kind == "personal" && l.canWrite } == true },
            encryptNew = encryptSub,
            onEncryptNew = ::toggleEncryptNew,
            onSetEncrypted = { item, on ->
                store.setEncrypted(item, on)?.let { changeId ->
                    graph.notices.show(if (on) encryptedWords else decryptedWords, undoWords) {
                        graph.appScope.launch { store.undo(changeId) }
                    }
                }
            },
            onOpenEncryption = onOpenEncryption,
        )
    }
}

private fun todayIn(zone: String?): LocalDate =
    LocalDate.now(runCatching { ZoneId.of(zone) }.getOrDefault(ZoneId.systemDefault()))

/** What the server reads from the line being typed, asked a moment after the last key. */
private class Preview(
    val chips: List<TodoParseToken>,
    val reading: TodoParseAnswer?,
)

@Composable
private fun Preview(
    store: TodosStore,
    text: String,
    listId: String?,
): Preview {
    var answer by remember { mutableStateOf<Pair<String, TodoParseAnswer>?>(null) }
    LaunchedEffect(text, listId) {
        val line = text.trim()
        if (line.isEmpty()) {
            answer = null
            return@LaunchedEffect
        }
        delay(PREVIEW_DELAY_MS)
        answer = store.preview(line, listId)?.let { line to it }
    }
    val current = answer?.takeIf { it.first == text.trim() }?.second
    return Preview(current?.tokens.orEmpty(), current)
}

private const val PREVIEW_DELAY_MS = 400L

/** The device's choice, on the todos preferences, whether new todos in a personal list are added encrypted. */
private const val ENCRYPT_NEW_PREF = "encrypt_new"
