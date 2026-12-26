package com.frederikberg.pai.todos

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.nav.TodoDoor
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.AddPlace
import com.frederikberg.pai.kit.todos.DeskRows
import com.frederikberg.pai.kit.todos.PageOrder
import com.frederikberg.pai.kit.todos.TodoBulk
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.kit.todos.TodoPage
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.addDeskSection
import com.frederikberg.pai.kit.todos.bulk
import com.frederikberg.pai.kit.todos.clearDoneFromDesk
import com.frederikberg.pai.kit.todos.mine
import com.frederikberg.pai.kit.todos.moveOnDesk
import com.frederikberg.pai.kit.todos.removeDeskSection
import com.frederikberg.pai.kit.todos.tagOfPage
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.ReplacesNavigationBar
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.add.AddTodoSheet
import com.frederikberg.pai.todos.browse.GoToSheet
import com.frederikberg.pai.todos.browse.TodoDaysList
import com.frederikberg.pai.todos.page.BulkButton
import com.frederikberg.pai.todos.page.TodosPageActions
import com.frederikberg.pai.todos.page.TodosPageScreen
import com.frederikberg.pai.todos.page.TodosPageUi
import com.frederikberg.pai.todos.pick.DayChoice
import com.frederikberg.pai.todos.pick.ListSheet
import com.frederikberg.pai.todos.pick.TagSheet
import com.frederikberg.pai.todos.pick.WhenSheet
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.focusWhenShown
import kotlinx.coroutines.launch

/** What stands over a page besides an open todo. */
private enum class Over { GoTo, Add, Order, Section, When, Move, Tags }

/**
 * A page of todos with everything that opens over it. [page] names it (`v/<view>`, `l/<list>`, `q/<query>`); null is
 * the app's first screen, which shows the page the person was on last, and the first view otherwise. [todo] is opened
 * over it, [door] is the part of the app a link leads to.
 */
@Composable
fun TodosRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    page: String?,
    todo: Int?,
    door: TodoDoor? = null,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val state by store.state.collectAsState()
    val prefs = remember(graph) { graph.prefs("todos") }
    val browse = remember(graph, connection) { graph.todoBrowseStore(connection) }
    val ahead by browse.state.collectAsState()
    // With what was just changed in the settings, so a new list is a page at once.
    val me = remember(state.me, state.drawn) { state.mine }
    val home = me?.let(::homePage)
    var picked by rememberSaveable { mutableStateOf(page ?: prefs.getString(LAST_PAGE, null)) }
    // A page that is gone since the last time is not come back to.
    val pageKey = picked?.takeIf { page != null || me == null || known(it, me) } ?: home

    var opened by rememberSaveable { mutableStateOf(listOfNotNull(todo?.toString())) }
    var over by rememberSaveable {
        mutableStateOf(
            when (door) {
                TodoDoor.Add -> Over.Add
                TodoDoor.GoTo -> Over.GoTo
                else -> null
            },
        )
    }
    var deskOpen by rememberSaveable { mutableStateOf(door == TodoDoor.Desk) }
    var arranging by rememberSaveable { mutableStateOf(false) }
    var folded by rememberSaveable(pageKey) { mutableStateOf(emptyList<String>()) }
    var selected by rememberSaveable(pageKey) { mutableStateOf<List<String>?>(null) }
    var deskAfter by rememberSaveable { mutableStateOf<String?>(null) }
    var toDesk by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val actions = rememberTodoActions(graph, connection)
    var searched by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (door == TodoDoor.Search && !searched) {
            searched = true
            nav.open(Route.TodosSearch)
        }
    }
    DisposableEffect(store, pageKey) {
        store.watch(pageKey, opened.lastOrNull())
        onDispose {
            // Leaving the page ends the tick grace: its ticked rows go at once.
            store.endTickGrace()
            store.unwatch()
        }
    }
    LaunchedEffect(opened) { store.showTodo(opened.lastOrNull()) }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            graph.notices.show(it)
            store.noticeShown()
        }
    }

    fun go(key: String?) {
        picked = key
        if (page == null) prefs.edit().putString(LAST_PAGE, key).apply()
    }
    BackHandler(page == null && home != null && pageKey != home) { go(null) }
    BackHandler(selected != null) { selected = null }
    ReplacesNavigationBar(selected != null)

    val lists = me?.lists.orEmpty()
    val listsById = lists.associateBy { it.id }
    val list = lists.firstOrNull { "l/${it.id}" == pageKey }
    val view = me?.views?.firstOrNull { "v/${it.id}" == pageKey }
    val answer = pageKey?.let { state.pages[it] } ?: TodoPage()
    val sections = TodoRows.sections(answer, state, pageKey)
    val days = view?.takeIf { it.layout == "agenda" || it.layout == "log" }
    val rows =
        if (days?.layout == "agenda") {
            ahead.ahead
                ?.let { it.late + it.days.todos.values }
                .orEmpty()
                .map { TodoRows.rowOf(it, state) }
        } else {
            sections.flatMap { it.rows }
        }.distinctBy { it.todo.id }
    val chosen: List<Todo> = selected.orEmpty().let { ids -> rows.filter { it.todo.id in ids }.map { it.todo } }
    val look = TodoRowLook.of(me, onToday = view?.builtin == "today")

    fun ref(item: Todo) = item.number?.toString() ?: item.id

    fun bulk(
        what: TodoBulk,
        words: Int,
        back: Int = words,
    ) {
        val done = store.bulk(what, chosen)
        val said =
            listOfNotNull(
                resources.getQuantityString(if (done.back) back else words, done.count, done.count).takeIf {
                    done.count >
                        0
                },
                resources.getQuantityString(R.plurals.todos_left_out, done.leftOut, done.leftOut).takeIf {
                    done.leftOut >
                        0
                },
            ).joinToString(" ")
        done.changeId?.let { actions.said(said, it) } ?: said.takeIf { it.isNotEmpty() }?.let(graph.notices::show)
        selected = null
    }

    val screen = rememberSaveableStateHolder()
    // Each page keeps its own place in its list while the person looks at another.
    screen.SaveableStateProvider(pageKey ?: "none") {
        TodosPageScreen(
            ui =
                TodosPageUi(
                    title =
                        list?.name ?: view?.name ?: pageKey?.let(::tagOfPage)?.let(TodoLook::leaf)
                            ?: stringResource(R.string.app_todos),
                    identity = if (me != null && pageKey != null) TodoLook.ofPage(pageKey, me) else null,
                    sections = sections,
                    count = if (answer.loaded && days == null) TodoRows.count(answer, state, pageKey) else null,
                    loaded = answer.loaded,
                    failed = answer.failed || (me == null && state.meFailed),
                    missing = me != null && pageKey != null && !known(pageKey, me),
                    more = answer.cursor != null,
                    refreshing = refreshing,
                    queued = state.queued.takeIf { answer.failed || it > QUIET_QUEUE } ?: 0,
                    canAdd = if (list != null) list.canWrite else lists.isEmpty() || lists.any { it.canWrite },
                    readOnlyList = list != null && !list.canWrite,
                    today = view?.builtin == "today",
                    list = list != null,
                    view = view != null,
                    selects = days?.layout != "log",
                    desk = DeskRows.of(state),
                    deskOpen = deskOpen,
                    arranging = arranging && deskOpen,
                    folded = folded.toSet(),
                    selected = selected?.toSet(),
                    canChange = { row: TodoRow -> listsById[row.todo.listId]?.canChange == true },
                ),
            look = look,
            acts =
                TodosPageActions(
                    onBack = nav::back,
                    onTitle = { over = Over.GoTo },
                    onSearch = { nav.open(Route.TodosSearch) },
                    onTick = { actions.tick(it.todo) },
                    onOpen = { opened = listOf(ref(it.todo)) },
                    onAdd = {
                        toDesk = false
                        over = Over.Add
                    },
                    onRefresh = {
                        scope.launch {
                            refreshing = true
                            store.refresh()
                            refreshing = false
                        }
                    },
                    onMore = { pageKey?.let { scope.launch { store.loadMore(it) } } },
                    onFold = { folded = if (it in folded) folded - it else folded + it },
                    onSelect = { row ->
                        val id = row?.todo?.id
                        val now = selected.orEmpty()
                        selected =
                            when {
                                id == null -> now
                                id in now -> (now - id).ifEmpty { null }
                                else -> now + id
                            }
                    },
                    onSelectAll = { selected = rows.map { it.todo.id } },
                    onSelectEnd = { selected = null },
                    onBulk = { button ->
                        when (button) {
                            BulkButton.Done ->
                                bulk(TodoBulk.Done, R.plurals.todos_done_many, R.plurals.todos_reopened_many)
                            BulkButton.Desk ->
                                bulk(TodoBulk.Desk, R.plurals.todos_desk_many, R.plurals.todos_off_desk_many)
                            BulkButton.Delete -> bulk(TodoBulk.Delete, R.plurals.todos_deleted_many)
                            BulkButton.When -> over = Over.When
                            BulkButton.Move -> over = Over.Move
                            BulkButton.Tags -> over = Over.Tags
                        }
                    },
                    onOrder = { over = Over.Order },
                    onEditView = { nav.open(Route.TodosSettings("views/${view?.id}")) },
                    onSettings = { nav.open(Route.TodosSettings()) },
                    onHelp = { nav.open(Route.TodosSettings("help")) },
                    onDesk = {
                        deskOpen = !deskOpen
                        arranging = false
                    },
                    onArrange = { arranging = !arranging },
                    onClearDone = {
                        val words = resources.getString(R.string.todos_desk_cleared)
                        store.clearDoneFromDesk()?.let { actions.said(words, it) }
                            ?: graph.notices.show(resources.getString(R.string.todos_desk_nothing_done))
                    },
                    onDeskMove = { key, after -> store.moveOnDesk(key, after) },
                    onAddToDesk = {
                        deskAfter = it
                        toDesk = true
                        over = Over.Add
                    },
                    onNewSection = { over = Over.Section },
                    onRemoveSection = {
                        actions.said(resources.getString(R.string.todos_section_removed), store.removeDeskSection(it))
                    },
                ),
            days =
                days?.let {
                    (
                        { free ->
                            TodoDaysList(
                                graph,
                                connection,
                                it,
                                free,
                                selected?.toSet(),
                                onSelect = { item ->
                                    val now = selected.orEmpty()
                                    selected = if (item.id in now) (now - item.id).ifEmpty { null } else now + item.id
                                },
                            ) { item -> opened = listOf(ref(item)) }
                        }
                    )
                },
        )
    }

    fun close() {
        over = null
    }
    when (over) {
        Over.GoTo -> GoToSheet(graph, connection, ::go, nav, ::close)
        Over.Add -> {
            val here = AddPlace.of(pageKey, me)
            val place =
                when {
                    !toDesk -> here
                    // On the desk it is for the day it stands there, whatever page is open.
                    deskAfter == null -> AddPlace(here.defaults.copy(desk = true, day = null), here.listId)
                    else -> AddPlace(here.defaults.copy(desk = null, day = null), here.listId, deskAfter = deskAfter)
                }
            AddTodoSheet(graph, connection, place, actions, ::close)
        }
        Over.Order ->
            OrderSheet(
                state.orders[pageKey] ?: PageOrder(),
                { order -> pageKey?.let { store.arrange(it, order) } },
                ::close,
            )
        Over.Section -> SectionSheet({ store.addDeskSection(it) }, ::close)
        Over.When ->
            WhenSheet(chosen.map { it.whenDay }.distinct().singleOrNull(), look.today, { choice ->
                val what =
                    when (choice) {
                        is DayChoice.On -> TodoBulk.Day(choice.day)
                        DayChoice.Someday -> TodoBulk.Someday
                        DayChoice.None -> TodoBulk.Day(null)
                    }
                bulk(what, R.plurals.todos_planned_many)
            }, ::close)
        Over.Move ->
            ListSheet(
                lists.filter { it.canChange && !it.archived },
                chosen.map { it.listId }.distinct().singleOrNull(),
                { bulk(TodoBulk.Move(it), R.plurals.todos_moved_many) },
                ::close,
                stringResource(R.string.todos_move_to),
            )
        Over.Tags -> {
            val all = chosen.flatMap { it.tags }.toSet()
            val shared = all.filter { tag -> chosen.all { tag in it.tags } }.toSet()
            TagSheet(
                me
                    ?.tags
                    .orEmpty()
                    .map { it.name }
                    .distinctBy { it.lowercase() }
                    .sortedBy { it.lowercase() },
                shared,
                look.tags,
                { add, remove -> bulk(TodoBulk.Tags(add, remove), R.plurals.todos_tagged_many) },
                ::close,
                mixed = all - shared,
            )
        }
        null -> Unit
    }
    opened.lastOrNull()?.let { ref ->
        key(ref) {
            TodoSheetHost(graph, connection, ref, { opened = opened + it }, nav) { opened = opened - ref }
        }
    }
}

/** The person's first view: Today unless they put another before it. */
private fun homePage(me: TodosMe): String? =
    (me.views.filter { it.pinned }.minByOrNull { it.rank } ?: me.views.minByOrNull { it.rank })?.let { "v/${it.id}" }
        ?: me.lists.firstOrNull()?.let { "l/${it.id}" }

private fun known(
    key: String,
    me: TodosMe,
) = key.startsWith("q/") || me.views.any { "v/${it.id}" == key } || me.lists.any { "l/${it.id}" == key }

/** How a list is grouped and sorted on this phone. */
@Composable
private fun OrderSheet(
    order: PageOrder,
    onPick: (PageOrder) -> Unit,
    onClose: () -> Unit,
) {
    PaiSheet(onClose, title = stringResource(R.string.todos_order)) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Choices(R.string.todos_group_by, GROUPS, order.group) { onPick(order.copy(group = it)) }
            Choices(R.string.todos_sort_by, SORTS, order.sort) { onPick(order.copy(sort = it)) }
        }
    }
}

@Composable
private fun Choices(
    title: Int,
    values: List<Pair<String, Int>>,
    chosen: String,
    onPick: (String) -> Unit,
) {
    SectionLabel(stringResource(title), inset = 4.dp)
    PaiGroup {
        values.forEach { (value, words) ->
            PaiRow(stringResource(words), trailing = { PaiRadio(value == chosen) }, onClick = { onPick(value) })
        }
    }
}

private val GROUPS =
    listOf(
        "none" to R.string.todos_group_none,
        "horizon" to R.string.todos_group_horizon,
        "tag" to R.string.todos_group_tag,
        "when" to R.string.todos_day,
    )
private val SORTS =
    listOf("hand" to R.string.todos_sort_hand, "when" to R.string.todos_day, "-created" to R.string.todos_sort_newest)

/** The name of a new section of the desk. */
@Composable
private fun SectionSheet(
    onAdd: (String) -> Unit,
    onClose: () -> Unit,
) {
    val name = rememberTextFieldState()
    PaiSheet(
        onClose,
        title = stringResource(R.string.todos_new_section),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.todos_section_add),
                { sheet.close { onAdd(name.text.toString()) } },
                Modifier.fillMaxWidth(),
                enabled = name.text.isNotBlank(),
            )
        },
    ) { sheet ->
        PaiField(
            name,
            stringResource(R.string.todos_section_hint),
            Modifier.padding(horizontal = 16.dp).focusWhenShown(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { if (name.text.isNotBlank()) sheet.close { onAdd(name.text.toString()) } },
        )
    }
}

/** The page the first screen showed last, on the todos preferences. */
private const val LAST_PAGE = "last_page"

/** So few changes on their way are no news; more of them are waiting for the network. */
private const val QUIET_QUEUE = 2
