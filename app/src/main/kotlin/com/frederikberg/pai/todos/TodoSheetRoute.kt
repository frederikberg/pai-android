package com.frederikberg.pai.todos

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.PickedFiles
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.dictation.RecordingBar
import com.frederikberg.pai.dictation.rememberDictatedText
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.todos.BodySave
import com.frederikberg.pai.kit.todos.NewTodo
import com.frederikberg.pai.kit.todos.Reminder
import com.frederikberg.pai.kit.todos.TickPress
import com.frederikberg.pai.kit.todos.TodoReminders
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodoUpload
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.kit.todos.TodosStore
import com.frederikberg.pai.kit.todos.addReminder
import com.frederikberg.pai.kit.todos.addSubtask
import com.frederikberg.pai.kit.todos.carriedTokens
import com.frederikberg.pai.kit.todos.childrenOf
import com.frederikberg.pai.kit.todos.delete
import com.frederikberg.pai.kit.todos.doneOn
import com.frederikberg.pai.kit.todos.drop
import com.frederikberg.pai.kit.todos.duplicate
import com.frederikberg.pai.kit.todos.filesOf
import com.frederikberg.pai.kit.todos.find
import com.frederikberg.pai.kit.todos.keepMyBody
import com.frederikberg.pai.kit.todos.linkSession
import com.frederikberg.pai.kit.todos.linksOf
import com.frederikberg.pai.kit.todos.mine
import com.frederikberg.pai.kit.todos.moveToList
import com.frederikberg.pai.kit.todos.moveUnder
import com.frederikberg.pai.kit.todos.removeFile
import com.frederikberg.pai.kit.todos.removeLink
import com.frederikberg.pai.kit.todos.removeReminder
import com.frederikberg.pai.kit.todos.repeatOf
import com.frederikberg.pai.kit.todos.restore
import com.frederikberg.pai.kit.todos.saveBody
import com.frederikberg.pai.kit.todos.setDay
import com.frederikberg.pai.kit.todos.setDeadline
import com.frederikberg.pai.kit.todos.setHorizon
import com.frederikberg.pai.kit.todos.setOnDesk
import com.frederikberg.pai.kit.todos.setRepeat
import com.frederikberg.pai.kit.todos.setSomeday
import com.frederikberg.pai.kit.todos.setTags
import com.frederikberg.pai.kit.todos.skip
import com.frederikberg.pai.kit.todos.snoozeReminder
import com.frederikberg.pai.kit.todos.takeTheirBody
import com.frederikberg.pai.kit.todos.unsavedBodyOf
import com.frederikberg.pai.kit.todos.useDefaultReminders
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.add.ENCRYPT_NEW
import com.frederikberg.pai.todos.add.NewTodoChips
import com.frederikberg.pai.todos.pick.DayChoice
import com.frederikberg.pai.todos.pick.DeadlineSheet
import com.frederikberg.pai.todos.pick.HorizonSheet
import com.frederikberg.pai.todos.pick.LengthSheet
import com.frederikberg.pai.todos.pick.ListSheet
import com.frederikberg.pai.todos.pick.PastDaySheet
import com.frederikberg.pai.todos.pick.ReminderChoice
import com.frederikberg.pai.todos.pick.ReminderSheet
import com.frederikberg.pai.todos.pick.RepeatSheet
import com.frederikberg.pai.todos.pick.TagSheet
import com.frederikberg.pai.todos.pick.WhenSheet
import com.frederikberg.pai.todos.sheet.Choice
import com.frederikberg.pai.todos.sheet.DescriptionEditor
import com.frederikberg.pai.todos.sheet.FileActions
import com.frederikberg.pai.todos.sheet.ParentSheet
import com.frederikberg.pai.todos.sheet.RemindersSheet
import com.frederikberg.pai.todos.sheet.Saved
import com.frederikberg.pai.todos.sheet.SessionPickSheet
import com.frederikberg.pai.todos.sheet.SubtaskLine
import com.frederikberg.pai.todos.sheet.TodoAct
import com.frederikberg.pai.todos.sheet.TodoFileViewer
import com.frederikberg.pai.todos.sheet.TodoHistoryHost
import com.frederikberg.pai.todos.sheet.TodoSheet
import com.frederikberg.pai.todos.sheet.TodoSheetActions
import com.frederikberg.pai.todos.sheet.TodoSheetUi
import com.frederikberg.pai.todos.sheet.handTodoFile
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate

/** What is said before encryption goes on or off: neither takes back what the server has seen. */
private enum class Question { Encrypt, Decrypt, NeedsKey }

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
    val waiting by remember(graph, connection) { graph.todoUploads(connection) }.waiting.collectAsState()
    val actions = rememberTodoActions(graph, connection)
    val resources = LocalResources.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val links = LocalUriHandler.current
    LaunchedEffect(ref) { store.showTodo(ref) }

    var choice by rememberSaveable { mutableStateOf<Choice?>(null) }
    var question by rememberSaveable { mutableStateOf<Question?>(null) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }

    val detail = state.details[ref]
    val todo = remember(state, ref) { state.find(ref) }
    val lists =
        state.me
            ?.lists
            .orEmpty()
    val ui =
        todo?.let {
            sheetUi(
                it,
                state,
                lists,
                detail?.children.orEmpty(),
                waiting.filter { w ->
                    w.todo.id == it.id
                },
            )
        }

    fun said(
        changeId: String,
        words: Int,
        vararg values: Any,
    ) = actions.said(resources.getString(words, *values), changeId)

    fun gone(words: Int) = graph.notices.show(resources.getString(words))
    val picked = rememberFilePickers(graph, connection) { ui?.todo }

    TodoSheet(
        ui,
        failed = ref in state.detailFailed,
        acts =
            TodoSheetActions(
                onDismiss = onClose,
                onTick = { row ->
                    // A tick closes the todo's sheet, back to the page, where its row stays drawn done for the grace.
                    actions.tick(row.todo) is TickPress.Done && row.todo.id == ui?.todo?.id
                },
                onRename = {
                    ui?.let { _ ->
                        rename(store, ui.todo, it) { change -> said(change, R.string.todos_said_title) }
                    }
                },
                onChoose = { choice = it },
                onAct = { act ->
                    val now = ui?.todo ?: return@TodoSheetActions
                    when (act) {
                        TodoAct.Desk ->
                            said(
                                store.setOnDesk(now, !now.onDesk),
                                if (now.onDesk) R.string.todos_said_desk_off else R.string.todos_said_desk_on,
                            )
                        TodoAct.MoveOut -> said(store.moveUnder(now, null), R.string.todos_said_moved_out)
                        TodoAct.Encrypt ->
                            question = if (state.keyOnPhone) Question.Encrypt else Question.NeedsKey
                        TodoAct.Decrypt -> question = Question.Decrypt
                        TodoAct.Duplicate ->
                            said(
                                store.duplicate(now, ui.children.map { it.todo }),
                                R.string.todos_said_duplicated,
                            )
                        TodoAct.Share -> {
                            val link = "${connection.serverUrl.trimEnd('/')}/apps/todos/t/${now.number}"
                            val send =
                                Intent(
                                    Intent.ACTION_SEND,
                                ).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
                            runCatching { context.startActivity(Intent.createChooser(send, null)) }
                        }
                        TodoAct.Skip -> said(store.skip(now), R.string.todos_said_skipped)
                        TodoAct.Drop -> said(store.drop(now), R.string.todos_said_dropped)
                        TodoAct.Delete -> said(store.delete(now), R.string.todos_said_deleted)
                        TodoAct.Restore -> said(store.restore(now), R.string.todos_said_restored)
                        TodoAct.Reopen -> said(store.reopen(now), R.string.todos_said_reopened)
                    }
                },
                onDescription = { writing = true },
                onKeepMine = { ui?.let { store.keepMyBody(it.todo) } },
                onTakeTheirs = { ui?.let { store.takeTheirBody(it.todo) } },
                onOpen = onOpen,
                onOpenEncryption = { nav.open(Route.SettingsPage(SettingsPage.Encryption.id)) },
                onLink = { runCatching { links.openUri(it) } },
                files =
                    picked.copy(
                        onOpen = { file ->
                            if (file.contentType.startsWith("image/")) {
                                viewing = file.id
                            } else {
                                scope.launch { handTodoFile(graph, connection, context, file, send = false) }
                            }
                        },
                        onRemove = { said(store.removeFile(it), R.string.todos_said_file_removed) },
                    ),
                onOpenLink = { link ->
                    if (link.kind == "session") {
                        nav.open(Route.Session(link.target))
                    } else {
                        val url = link.url.ifEmpty { link.target }
                        val whole = if (url.startsWith("/")) connection.serverUrl.trimEnd('/') + url else url
                        runCatching { links.openUri(whole) }
                    }
                },
                onRemoveLink = { said(store.removeLink(it), R.string.todos_said_link_removed) },
            ),
        addSubtask =
            if (ui != null && ui.canWrite && ui.todo.status.isOpen) {
                { NewSubtask(graph, store, state, ui) }
            } else {
                null
            },
    )
    if (ui == null) return

    choice?.let { open ->
        Choices(graph, connection, open, ui, state, { choice = it }) { change, words -> actions.said(words, change) }
    }
    if (writing) {
        val sending = state.drawn.any { d -> !d.applied && d.ops.any { it.isBodyOf(ui.todo.id) } }
        DescriptionEditor(
            ui.row.title,
            ui.body.orEmpty(),
            saved = if (sending) rememberSaved(state.queued) else Saved.Yes,
            onSave = { text ->
                when (store.saveBody(store.state.value.find(ref) ?: ui.todo, text)) {
                    BodySave.Later -> false
                    BodySave.Taken -> true
                    BodySave.Impossible -> true.also { gone(R.string.e2e_encrypt_needs_key) }
                }
            },
            onClose = { writing = false },
            recording =
                if (ui.row.encrypted) {
                    // What is dictated is read by the server, which must not see these words.
                    null
                } else {
                    { field, onEnd ->
                        val dictated = rememberDictatedText(field)
                        RecordingBar(graph, connection, "todo-description", onWords = dictated::write, onEnd = {
                            dictated.done()
                            onEnd()
                        })
                    }
                },
        )
    }
    viewing?.let { id -> TodoFileViewer(graph, connection, ui.files, id) { viewing = null } }
    when (question) {
        Question.Encrypt ->
            PaiDialog(
                stringResource(R.string.todos_one_encrypt_title),
                stringResource(R.string.e2e_encrypt_note),
                stringResource(R.string.e2e_encrypt),
                stringResource(R.string.e2e_cancel),
                onConfirm = {
                    question = null
                    store.setEncrypted(ui.todo, true)?.let { said(it, R.string.e2e_encrypted_notice) }
                        ?: gone(R.string.todos_search_unreachable)
                },
                onDismiss = { question = null },
                destructive = false,
            )
        Question.Decrypt ->
            PaiDialog(
                stringResource(R.string.e2e_decrypt_title),
                stringResource(R.string.e2e_decrypt_text),
                stringResource(R.string.e2e_decrypt),
                stringResource(R.string.e2e_cancel),
                onConfirm = {
                    question = null
                    store.setEncrypted(ui.todo, false)?.let { said(it, R.string.e2e_decrypted_notice) }
                },
                onDismiss = { question = null },
                confirmModifier = Modifier.testTag(TodosTags.DECRYPT_CONFIRM),
            )
        Question.NeedsKey ->
            PaiDialog(
                stringResource(R.string.e2e_encrypt),
                stringResource(R.string.e2e_encrypt_needs_key),
                stringResource(R.string.e2e_open_settings),
                stringResource(R.string.e2e_cancel),
                onConfirm = {
                    question = null
                    nav.open(Route.SettingsPage(SettingsPage.Encryption.id))
                },
                onDismiss = { question = null },
                destructive = false,
            )
        null -> Unit
    }
}

private fun JsonObject.isBodyOf(todo: String) =
    this["op"] == JsonPrimitive("todo.body") && this["todo"] == JsonPrimitive(todo)

/** A save is on its way for a moment before it counts as waiting for the network. */
@Composable
private fun rememberSaved(queued: Int): Saved {
    var saved by remember { mutableStateOf(Saved.Sending) }
    LaunchedEffect(queued) {
        delay(PATIENCE_MS)
        saved = Saved.Waiting
    }
    return saved
}

private const val PATIENCE_MS = 4_000L

private fun sheetUi(
    todo: Todo,
    state: TodosState,
    lists: List<TodoList>,
    children: List<Todo>,
    uploads: List<TodoUpload>,
): TodoSheetUi {
    val row = TodoRows.rowOf(todo, state)
    val detail = state.details.values.firstOrNull { it.todo.id == todo.id }
    return TodoSheetUi(
        row,
        TodoRowLook.of(state.me),
        body = TodoRows.bodyOf(todo, state),
        list = lists.firstOrNull { it.id == row.todo.listId },
        nudges = TodoReminders.of(todo, detail?.nudges.orEmpty(), state),
        children = state.childrenOf(todo, children),
        files = state.filesOf(todo),
        uploads = uploads,
        links = state.linksOf(todo),
        unsaved = state.unsavedBodyOf(todo.id),
        conflict = state.unsaved[todo.id]?.conflict == true,
        keyOnPhone = state.keyOnPhone,
    )
}

/** Saves a new title and answers the change with [onSaved]; nothing when it is the old one. */
private fun rename(
    store: TodosStore,
    todo: Todo,
    title: String,
    onSaved: (String) -> Unit,
) {
    val before =
        store.state.value.drawn
            .lastOrNull()
            ?.changeId
    store.rename(todo, title)
    store.state.value.drawn
        .lastOrNull()
        ?.changeId
        ?.takeIf { it != before }
        ?.let(onSaved)
}

/** The line that adds a subtask, with what the server read in it; a half-typed one is kept for the next time. */
@Composable
private fun NewSubtask(
    graph: AppGraph,
    store: TodosStore,
    state: TodosState,
    ui: TodoSheetUi,
) {
    val prefs = remember(graph) { graph.prefs("todos") }
    val kept = "subtask_line_${ui.todo.id}"
    val field = rememberTextFieldState(remember(kept) { prefs.getString(kept, "").orEmpty() })
    var open by rememberSaveable { mutableStateOf(false) }
    var draft by remember { mutableStateOf(NewTodo("")) }
    var lock by remember { mutableStateOf(prefs.getBoolean(ENCRYPT_NEW, false)) }
    // Encrypted todos live only in the person's own personal lists, written with the key this phone holds.
    val lockable = state.keyOnPhone && ui.encryptable
    val encrypt = lockable && lock
    LaunchedEffect(field, encrypt) {
        snapshotFlow { field.text.toString() }.collectLatest { text ->
            prefs.edit().run { if (text.isBlank()) remove(kept) else putString(kept, text) }.apply()
            val reading = draft.reading
            draft =
                draft.copy(
                    line = text,
                    reading = reading?.copy(tokens = carriedTokens(reading.tokens, draft.line, text)),
                )
            // An encrypted line is never sent to the server's reader.
            if (text.isBlank() || encrypt) {
                draft = NewTodo(text)
                return@collectLatest
            }
            delay(READ_DELAY_MS)
            store.preview(text, ui.todo.listId)?.let { draft = draft.copy(reading = it) }
        }
    }

    fun add() {
        val text = field.text.toString().trim()
        if (text.isEmpty()) return
        val reading = draft.reading?.takeIf { draft.line == field.text.toString() }
        val made = store.addSubtask(ui.todo, draft.copy(line = text, reading = reading, encrypt = encrypt))
        if (made != null) {
            field.clearText()
            draft = NewTodo("")
        }
    }
    SubtaskLine(field, open, { open = true }, ::add, count = ui.children.size) {
        if (lockable) {
            ChipRow {
                PaiChip(
                    stringResource(R.string.e2e_encrypted),
                    Modifier.testTag(TodosTags.ENCRYPT_NEW),
                    icon = PaiIcons.lock,
                    selected = lock,
                ) {
                    lock = !lock
                    prefs.edit().putBoolean(ENCRYPT_NEW, lock).apply()
                }
            }
        }
        if (!encrypt && draft.tokens.isNotEmpty()) {
            NewTodoChips(draft, ui.look.today.toString(), ui.look) { what, tag -> draft = draft.without(what, tag) }
        }
    }
}

/** How long the line has to be quiet before the server reads it. */
private const val READ_DELAY_MS = 350L

/** The sheet of the field being chosen, over the todo's. [said] hears of each change and what to say of it. */
@Composable
private fun Choices(
    graph: AppGraph,
    connection: Connection,
    open: Choice,
    ui: TodoSheetUi,
    state: TodosState,
    onChoose: (Choice?) -> Unit,
    said: (changeId: String, words: String) -> Unit,
) {
    val store = graph.todosStore(connection)
    val resources = LocalResources.current
    val context = LocalContext.current
    val todo = ui.todo
    val today = ui.look.today
    val close = { onChoose(null) }

    fun say(
        changeId: String,
        words: Int,
        vararg values: Any,
    ) = said(changeId, resources.getString(words, *values))
    when (open) {
        Choice.When ->
            WhenSheet(todo.whenDay, today, { chosen ->
                when (chosen) {
                    is DayChoice.On ->
                        if (chosen.day != todo.whenDay) {
                            val words = TodoWords.planned(context, chosen.day, today).orEmpty()
                            say(store.setDay(todo, chosen.day), R.string.todos_said_day, words)
                        }
                    DayChoice.Someday -> say(store.setSomeday(todo), R.string.todos_said_someday)
                    DayChoice.None ->
                        if (todo.whenDay != null || todo.someday) {
                            say(store.setDay(todo, null), R.string.todos_said_no_day)
                        }
                }
            }, close)
        Choice.Length ->
            LengthSheet(todo.whenDay?.minutes, { minutes ->
                todo.whenDay?.takeIf { it.minutes != minutes }?.let {
                    say(store.setDay(todo, it.copy(minutes = minutes)), R.string.todos_said_length)
                }
            }, close)
        Choice.Reminders ->
            RemindersSheet(
                ui,
                state.me?.nudgeDevices,
                TodoReminders.usual(todo, state.mine?.prefs?.defaultNudges),
                onAdd = { say(store.addReminder(todo, it), R.string.todos_said_reminder) },
                onUsual = { say(store.useDefaultReminders(todo), R.string.todos_said_reminder) },
                onOther = { onChoose(Choice.Reminder) },
                onRemove = { say(store.removeReminder(it), R.string.todos_said_no_reminder) },
                onAgain = { say(store.snoozeReminder(it, AGAIN_MINUTES), R.string.todos_said_snoozed) },
                onClose = close,
            )
        Choice.Reminder ->
            ReminderSheet(todo.whenDay?.time != null, today, TodoReminders.proposed(todo.whenDay), { chosen ->
                val reminder =
                    when (chosen) {
                        ReminderChoice.AtItsTime -> Reminder.Before(0)
                        is ReminderChoice.At -> Reminder.At(chosen.date, chosen.time)
                    }
                say(store.addReminder(todo, reminder), R.string.todos_said_reminder)
            }, { onChoose(Choice.Reminders) })
        Choice.Tags -> {
            // A tag belongs to a list, so those of the todo's own come first; one from elsewhere is made there too.
            val all =
                state.me?.tags.orEmpty().sortedWith(
                    compareBy({ it.listId != todo.listId }, { it.name.lowercase() }),
                )
            TagSheet(
                (todo.tags + all.map { it.name }).distinctBy { it.lowercase() },
                todo.tags.toSet(),
                ui.look.tags,
                { add, remove ->
                    if (add.isNotEmpty() || remove.isNotEmpty()) {
                        say(store.setTags(todo, add, remove), R.string.todos_said_tags)
                    }
                },
                close,
            )
        }
        Choice.Deadline ->
            DeadlineSheet(todo.deadline, today, { due ->
                if (due != todo.deadline) {
                    say(
                        store.setDeadline(todo, due),
                        if (due == null) R.string.todos_said_no_deadline else R.string.todos_said_deadline,
                    )
                }
            }, close)
        Choice.Horizon ->
            HorizonSheet(todo.horizon, { horizon ->
                if (horizon != todo.horizon) {
                    say(
                        store.setHorizon(todo, horizon),
                        R.string.todos_said_horizon,
                        TodoWords.horizon(context, horizon),
                    )
                }
            }, close)
        Choice.Repeat ->
            RepeatSheet(
                repeatOf(todo),
                todo.whenDay?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() } ?: today,
                { rule ->
                    if (rule != repeatOf(todo)) {
                        say(
                            store.setRepeat(todo, rule),
                            if (rule == null) R.string.todos_said_no_repeat else R.string.todos_said_repeat,
                        )
                    }
                },
                close,
                onSkip =
                    if (todo.repeat != null && todo.status.isOpen) {
                        { say(store.skip(todo), R.string.todos_said_skipped) }
                    } else {
                        null
                    },
            )
        Choice.List ->
            ListSheet(
                state.me
                    ?.lists
                    .orEmpty()
                    .filter { it.canChange && !it.archived },
                todo.listId,
                { id ->
                    val name =
                        state.me
                            ?.lists
                            ?.firstOrNull { it.id == id }
                            ?.name
                            .orEmpty()
                    if (id != todo.listId) say(store.moveToList(todo, id), R.string.todos_said_moved, name)
                },
                close,
                stringResource(R.string.todos_move_to),
            )
        Choice.Parent ->
            ParentSheet(todo, state, connection.api, { parent ->
                say(
                    store.moveUnder(todo, parent),
                    R.string.todos_said_moved_under,
                    TodoRows.rowOf(parent, state).title,
                )
            }, close)
        Choice.Session ->
            SessionPickSheet(connection.api, { session ->
                val name = session.title ?: resources.getString(R.string.todos_session_untitled)
                say(store.linkSession(todo, session.id, session.title), R.string.todos_said_linked, name)
            }, close)
        Choice.DoneOn ->
            PastDaySheet(stringResource(R.string.todos_one_done_earlier), today, { day ->
                say(store.doneOn(todo, day), R.string.todos_said_done_on, TodoWords.day(context, day, today))
            }, close)
        Choice.History -> TodoHistoryHost(graph, connection, ui, state, close)
    }
}

private const val AGAIN_MINUTES = 60

/** The three ways a file gets to a todo, each starting its own app; what they bring is on its way at once. */
@Composable
private fun rememberFilePickers(
    graph: AppGraph,
    connection: Connection,
    todo: () -> Todo?,
): FileActions {
    val context = LocalContext.current
    val uploads = remember(graph, connection) { graph.todoUploads(connection) }
    val failed = stringResource(R.string.todos_one_open_failed)

    fun bring(uris: List<Uri>) {
        val target = todo() ?: return
        graph.appScope.launch {
            val files = PickedFiles.read(context, uris)
            files.forEach { uploads.add(target, it.filename, it.contentType, it.bytes) }
            if (files.size < uris.size) graph.notices.show(failed)
        }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { bring(it) }
    val documents = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { bring(it) }
    // Kept across the activity being recreated while the camera app is in front.
    var shot by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            shot?.takeIf { taken }?.let { bring(listOf(it)) }
        }
    return FileActions(
        onRetry = uploads::retry,
        onForget = uploads::forget,
        onPhoto = {
            photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        },
        onCamera = {
            PickedFiles.cameraTarget(context).also {
                shot = it
                camera.launch(it)
            }
        },
        onFile = { documents.launch(arrayOf("*/*")) },
    )
}
