package com.frederikberg.pai.todos.search

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoRecent
import com.frederikberg.pai.contract.TodoSearchAnswer
import com.frederikberg.pai.contract.TodoSearchHit
import com.frederikberg.pai.contract.TodoTextPart
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.dictation.RecordingBar
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.KeptSearch
import com.frederikberg.pai.kit.todos.Settled
import com.frederikberg.pai.kit.todos.TodoPlace
import com.frederikberg.pai.kit.todos.TodoPlaces
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodoSearching
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.kit.todos.addAsTyped
import com.frederikberg.pai.kit.todos.mine
import com.frederikberg.pai.kit.todos.tagPage
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.Tick
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodoSheetHost
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.browse.PlaceRow
import com.frederikberg.pai.todos.ink
import com.frederikberg.pai.todos.rememberTodoActions
import com.frederikberg.pai.todos.todoBrowseStore
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.todos.toneOf
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Finding a todo by words. */
@Composable
fun TodoSearchScreen(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val browse = remember(graph, connection) { graph.todoBrowseStore(connection) }
    val state by store.state.collectAsState()
    val actions = rememberTodoActions(graph, connection)
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val field = rememberTextFieldState()
    val text = field.text.toString()
    var answer by remember { mutableStateOf<TodoSearchAnswer?>(null) }
    var failed by remember { mutableStateOf(false) }
    var again by remember { mutableStateOf(0) }
    var recording by rememberSaveable { mutableStateOf(false) }
    var help by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(store) { store.loadMe() }
    // The answer on screen stays until the one for the new text is there; a change made here asks again.
    LaunchedEffect(text, again, state.me?.seq, state.ticked.isEmpty()) {
        if (state.ticked.isNotEmpty()) return@LaunchedEffect
        if (text.isNotEmpty()) delay(TYPING_MS)
        val found = browse.search(text)
        failed = found == null
        if (found != null) answer = found
    }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            graph.notices.show(it)
            store.noticeShown()
        }
    }
    LaunchedEffect(opened) { store.showTodo(opened.lastOrNull()) }

    fun open(todo: Todo) {
        scope.launch { browse.opened(TodoRecent("todo", todo.id)) }
        opened = listOf(todo.number?.toString() ?: todo.id)
    }

    fun go(place: TodoPlace) {
        val target =
            when (place.kind) {
                TodoPlace.Kind.View -> TodoRecent("view", place.key.drop(2))
                TodoPlace.Kind.List -> TodoRecent("list", place.key.drop(2))
                TodoPlace.Kind.Tag ->
                    state.me?.tags?.firstOrNull { it.name == place.name }?.let {
                        TodoRecent("tag", "${it.listId}:${it.name}")
                    }
            }
        graph.appScope.launch { target?.let { browse.opened(it) } }
        nav.open(Route.TodosPage(place.key))
    }

    fun add(words: String) {
        val change = store.addAsTyped(words)
        field.clearText()
        scope.launch {
            when (store.settle(change)) {
                is Settled.Taken -> actions.said(resources.getString(R.string.todos_added, words.trim()), change)
                Settled.Waiting -> graph.notices.show(resources.getString(R.string.todos_saved_here))
                // The words come back unless something else was typed meanwhile.
                is Settled.Refused -> if (field.text.isEmpty()) field.setTextAndPlaceCursorAtEnd(words)
            }
        }
    }
    SearchScreen(
        ui =
            SearchUi(
                text = text,
                answer = answer,
                failed = failed,
                state = state,
                recents = recents(answer, state.mine),
                keep = TodoSearching.keep(answer, text),
                add = TodoSearching.add(answer, text),
                recording = recording,
            ),
        acts =
            SearchActions(
                onBack = nav::back,
                onDictate = { recording = true },
                onClear = { field.clearText() },
                onText = { field.setTextAndPlaceCursorAtEnd(it) },
                onOpen = ::open,
                onTick = { actions.tick(it) },
                onGo = ::go,
                onAdd = ::add,
                onKeep = { nav.open(Route.TodosSettings("views/new/${Uri.encode(it.name)}/${Uri.encode(it.query)}")) },
                onHelp = { help = true },
                onRetry = { again++ },
            ),
        recorder = {
            RecordingBar(
                graph,
                connection,
                "todos-search",
                onWords = { field.setTextAndPlaceCursorAtEnd(it) },
                onEnd = { recording = false },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        },
    ) { onSearch ->
        PaiField(
            field,
            stringResource(R.string.todos_search_hint),
            Modifier.focusWhenShown().testTag(TodosTags.SEARCH_FIELD),
            trailing = {
                if (text.isEmpty()) {
                    PaiIconButton(PaiIcons.mic, stringResource(R.string.todos_one_dictate), { recording = true })
                } else {
                    PaiIconButton(PaiIcons.close, stringResource(R.string.todos_search_clear), { field.clearText() })
                }
            },
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Search,
                ),
            onKeyboardAction = { onSearch() },
        )
    }
    if (help) {
        SearchHelp(answer?.examples ?: EXAMPLES, { field.setTextAndPlaceCursorAtEnd(it) }) { help = false }
    }
    opened.lastOrNull()?.let { ref ->
        key(ref) { TodoSheetHost(graph, connection, ref, { opened = opened + it }, nav) { opened = opened - ref } }
    }
}

/** How long typing rests before the search is asked. */
private const val TYPING_MS = 120L
private val EXAMPLES = listOf("is:done", "deadline:<=7d")

internal data class SearchUi(
    val text: String,
    val answer: TodoSearchAnswer?,
    val failed: Boolean,
    val state: TodosState,
    val recents: List<Recent>,
    val keep: KeptSearch?,
    /** The words a todo would be added with. */
    val add: String?,
    val recording: Boolean = false,
)

/** Something looked for before that can be gone to again: a place, or a search. */
internal data class Recent(
    val name: String,
    val place: TodoPlace? = null,
)

internal class SearchActions(
    val onBack: () -> Unit = {},
    val onDictate: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onText: (String) -> Unit = {},
    val onOpen: (Todo) -> Unit = {},
    val onTick: (Todo) -> Unit = {},
    val onGo: (TodoPlace) -> Unit = {},
    val onAdd: (String) -> Unit = {},
    val onKeep: (KeptSearch) -> Unit = {},
    val onHelp: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** What the server remembers, as far as it can still be gone to. Opened todos come without their names and stay out. */
private fun recents(
    answer: TodoSearchAnswer?,
    me: TodosMe?,
): List<Recent> {
    val places = TodoPlaces.of(me)
    val all = (places.favourites + places.moreViews + places.lists + places.tags).associateBy { it.key }
    return answer
        ?.recents
        .orEmpty()
        .mapNotNull { recent ->
            when (recent.kind) {
                "view" -> all["v/${recent.target}"]
                "list" -> all["l/${recent.target}"]
                "tag" -> all[tagPage(recent.target.substringAfter(':'))]
                "query" -> return@mapNotNull Recent(recent.target)
                else -> null
            }?.let { Recent(it.name, it) }
        }.plus(answer?.repeated.orEmpty().map { Recent(it) })
        .distinctBy { it.name.lowercase() to it.place?.kind }
}

@Composable
internal fun SearchScreen(
    ui: SearchUi,
    acts: SearchActions,
    recorder: @Composable () -> Unit = {},
    field: @Composable (onSearch: () -> Unit) -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    PaiScaffold(
        topBar = {
            PushedBar(
                acts.onBack,
                actions = {
                    MoreButton(Modifier.testTag(TodosTags.MORE)) {
                        Item(
                            stringResource(R.string.todos_search_keep),
                            PaiIcons.star,
                            enabled = ui.keep != null,
                        ) { ui.keep?.let(acts.onKeep) }
                        Item(stringResource(R.string.todos_search_help), Sign.Help.icon, onClick = acts.onHelp)
                    }
                },
            ) { field { keyboard?.hide() } }
        },
        bottomBar = if (ui.recording) recorder else null,
    ) { free ->
        LazyColumn(
            Modifier.fillMaxSize().testTag(TodosTags.SEARCH_RESULTS),
            contentPadding = free,
        ) {
            if (ui.failed) {
                item(key = "failed") {
                    EmptyState(
                        PaiIcons.cloud,
                        stringResource(R.string.todos_search_failed),
                        stringResource(R.string.todos_failed_text),
                        action = NoticeAction(stringResource(R.string.todos_retry), acts.onRetry),
                    )
                }
            }
            val answer = ui.answer
            when {
                answer == null -> Unit
                ui.text.isBlank() -> before(ui, acts)
                else -> found(answer, ui, acts)
            }
        }
    }
}

/** Before anything is typed: what was looked for lately, and what the field takes. */
private fun LazyListScope.before(
    ui: SearchUi,
    acts: SearchActions,
) {
    if (ui.recents.isNotEmpty()) {
        item(key = "recents") {
            SectionLabel(stringResource(R.string.todos_search_recent), inset = 16.dp)
            ChipRow {
                ui.recents.forEach { recent ->
                    PaiChip(
                        recent.name,
                        icon =
                            recent.place?.let {
                                com.frederikberg.pai.todos
                                    .todoIcon(it.look.icon)
                            } ?: PaiIcons.history,
                    ) { recent.place?.let(acts.onGo) ?: acts.onText(recent.name) }
                }
            }
        }
    }
    item(key = "help") {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
            Text(stringResource(R.string.todos_search_intro), style = PaiType.body2, color = PaiColors.current.on2)
            PaiGroup(Modifier.padding(top = 16.dp)) {
                PaiRow(
                    stringResource(R.string.todos_search_help),
                    leading = { PaiIcon(Sign.Help.icon, null, tint = PaiColors.current.on2) },
                    opens = RowOpens.Place,
                    onClick = acts.onHelp,
                )
            }
        }
    }
}

private fun LazyListScope.found(
    answer: TodoSearchAnswer,
    ui: SearchUi,
    acts: SearchActions,
) {
    answer.query.corrections.forEach {
        item(key = "corrected-${it.from}") { Note(stringResource(R.string.todos_search_corrected, it.to, it.from)) }
    }
    val places = TodoPlaces.of(ui.state.mine)
    val all = (places.favourites + places.moreViews + places.lists + places.tags).associateBy { it.key }
    val hits =
        answer.views.map { it.lead to all["v/${it.view.id}"] } +
            answer.lists.map { it.lead to all["l/${it.list.id}"] } +
            answer.tags.map { it.lead to all[tagPage(it.tag.name)] }
    val known = hits.mapNotNull { (lead, place) -> place?.let { lead to it } }.distinctBy { it.second.key }
    // A place that begins with everything typed is likely what is meant; the others come after the todos.
    val first = known.filter { it.first }.map { it.second }.take(LEADING)
    places("lead", first, acts)
    val todos = (listOfNotNull(answer.top) + answer.todos).distinctBy { it.todo.id }
    todos(todos, ui, acts)
    if (answer.fewer.isNotEmpty()) {
        item(key = "fewer") { SectionLabel(stringResource(R.string.todos_search_fewer), inset = 16.dp) }
        todos(answer.fewer.filter { hit -> todos.none { it.todo.id == hit.todo.id } }, ui, acts)
    }
    val rest = known.map { it.second } - first.toSet()
    if (rest.isNotEmpty()) {
        item(key = "go") { SectionLabel(stringResource(R.string.todos_go_to_title), inset = 16.dp) }
        places("rest", rest, acts)
    }
    if (todos.isEmpty() && answer.fewer.isEmpty() && known.isEmpty()) {
        item(key = "none") {
            EmptyState(
                PaiIcons.search,
                stringResource(R.string.todos_search_none),
                stringResource(R.string.todos_search_none_text),
            )
        }
    }
    val offer = ui.add ?: return
    item(key = "add") {
        PaiGroup(Modifier.padding(16.dp)) {
            PaiRow(
                stringResource(R.string.todos_search_add, offer.trim()),
                Modifier.testTag(TodosTags.SEARCH_ADD),
                leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
                titleStyle = PaiType.row.copy(color = PaiColors.current.accentText),
                onClick = { acts.onAdd(offer) },
            )
        }
    }
}

private const val LEADING = 3

private fun LazyListScope.places(
    where: String,
    places: List<TodoPlace>,
    acts: SearchActions,
) = itemsIndexed(places, key = { _, it -> "$where/${it.key}" }) { _, place -> PlaceRow(place) { acts.onGo(place) } }

private fun LazyListScope.todos(
    hits: List<TodoSearchHit>,
    ui: SearchUi,
    acts: SearchActions,
) = itemsIndexed(hits, key = { _, it -> it.todo.id }) { index, hit ->
    val row = TodoRows.rowOf(hit.todo, ui.state)
    val list =
        ui.state.me
            ?.lists
            ?.firstOrNull { it.id == row.todo.listId }
    HitRow(
        hit,
        row,
        TodoRowLook.of(ui.state.me),
        canTick = list?.canChange == true,
        modifier = Modifier.hairlineAbove(index > 0),
        onTick = { acts.onTick(hit.todo) },
        onOpen = { acts.onOpen(row.todo) },
    )
}

/** A found todo: its title with what matched marked, where it is, and the text that matched when it is not the title. */
@Composable
private fun HitRow(
    hit: TodoSearchHit,
    row: TodoRow,
    look: TodoRowLook,
    canTick: Boolean,
    modifier: Modifier,
    onTick: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = PaiColors.current
    val day = row.todo.whenDay
    // Once the person renamed it, or it is sealed, the server's marks belong to another text.
    val same = hit.titleParts.joinToString("") { it.t } == row.title
    val snippet = hit.snippet?.parts?.takeIf { it.isNotEmpty() }
    PaiRow(
        title = if (same) hit.titleParts.marked() else AnnotatedString(row.title),
        leading = { Tick(row, canTick, onTick) },
        second =
            snippet?.marked()
                ?: hit.breadcrumb.takeIf { it.isNotEmpty() }?.let { AnnotatedString(it.joinToString(" › ")) },
        value =
            day?.takeUnless { row.done }?.let { TodoWords.planned(LocalContext.current, it, look.today) },
        valueStyle =
            PaiType.meta.copy(
                fontWeight = FontWeight.SemiBold,
                color = day?.let { toneOf(it.date, it.time, look).ink } ?: colors.on3,
            ),
        titleStyle =
            if (row.done) {
                PaiType.row.copy(color = colors.on3, textDecoration = TextDecoration.LineThrough)
            } else {
                PaiType.row
            },
        titleIcon = if (row.encrypted) PaiIcons.lock else null,
        titleLines = 3,
        atFirstLine = true,
        onClick = onOpen,
        modifier = modifier.testTag(TodosTags.row(row.todo.id)),
    )
}

@Composable
private fun List<TodoTextPart>.marked(): AnnotatedString {
    val mark = SpanStyle(color = PaiColors.current.accentText, fontWeight = FontWeight.Bold)
    return buildAnnotatedString {
        forEach { part ->
            if (part.m) withStyle(mark) { append(part.t) } else append(part.t)
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(
        text,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )

/** What the field takes, with examples to try. */
@Composable
private fun SearchHelp(
    examples: List<String>,
    onTry: (String) -> Unit,
    onClose: () -> Unit,
) = PaiSheet(onClose, title = stringResource(R.string.todos_search_help)) { sheet ->
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(stringResource(R.string.todos_search_help_text), style = PaiType.body, color = PaiColors.current.on)
        SectionLabel(stringResource(R.string.todos_search_try), inset = 4.dp)
        PaiGroup {
            examples.forEach { example ->
                PaiRow(example, titleStyle = PaiType.mono, onClick = { sheet.close { onTry(example) } })
            }
        }
    }
}
