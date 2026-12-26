package com.frederikberg.pai.todos

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.todos.TickPress
import com.frederikberg.pai.kit.todos.TodoDates
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.add.ENCRYPT_NEW
import kotlinx.coroutines.launch

/** One todo over the page: [ref] is its number or id. [onOpen] opens another one (a subtask) over it. */
@Composable
fun TodoSheetHost(
    graph: AppGraph,
    connection: Connection,
    ref: String,
    onOpen: (ref: String) -> Unit,
    nav: AppNavigator,
    onClose: () -> Unit,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val state by store.state.collectAsState()
    val actions = rememberTodoActions(graph, connection)
    LaunchedEffect(ref) { store.showTodo(ref) }
    val listsById =
        state.me
            ?.lists
            .orEmpty()
            .associateBy { it.id }
    val prefs = remember(graph) { graph.prefs("todos") }
    var draft by rememberSaveable(ref) { mutableStateOf("") }
    var encryptChoice by remember { mutableStateOf(prefs.getBoolean(ENCRYPT_NEW, false)) }

    // Encrypted todos live only in the person's own personal lists, written with the key this phone holds.
    fun personal(listId: String?) = listsById[listId]?.let { it.kind == "personal" && it.canWrite } == true
    val parent = state.details[ref]?.todo
    val encryptSub = if (state.keyOnPhone && personal(parent?.listId)) encryptChoice else null
    // An encrypted line is never sent to the server's reader.
    val line = Preview(store, if (encryptSub == true) "" else draft, null)
    val encryptedWords = stringResource(R.string.e2e_encrypted_notice)
    val decryptedWords = stringResource(R.string.e2e_decrypted_notice)
    TodoSheet(
        state = state,
        ref = ref,
        listName = { listsById[it.listId]?.name },
        canWrite = { listsById[it.listId]?.canWrite == true },
        canChange = { listsById[it.listId]?.canChange == true },
        today = TodoDates.today(state.me?.prefs),
        draft = draft,
        chips = line.chips,
        onDraft = { draft = it },
        onAddSubtask = { under ->
            val text = draft
            graph.appScope.launch {
                store.add(text, under.listId, under.id, null, line.reading, encryptSub == true)
            }
            draft = ""
        },
        onTick = { item ->
            // A tick closes the todo's sheet, back to the page, where its row stays drawn done for the grace.
            if (actions.tick(item) is TickPress.Done && item.id == parent?.id) onClose()
        },
        onRename = store::rename,
        onOpenChild = { onOpen(it.number?.toString() ?: it.id) },
        onDismiss = onClose,
        encryptable = { personal(it.listId) },
        encryptNew = encryptSub,
        onEncryptNew = {
            encryptChoice = !encryptChoice
            prefs.edit().putBoolean(ENCRYPT_NEW, encryptChoice).apply()
        },
        onSetEncrypted = { item, on ->
            store.setEncrypted(item, on)?.let { actions.said(if (on) encryptedWords else decryptedWords, it) }
        },
        onOpenEncryption = { nav.open(Route.SettingsPage(SettingsPage.Encryption.id)) },
    )
}
