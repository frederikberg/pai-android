package com.frederikberg.pai.todos.page

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.todos.DeskRow
import com.frederikberg.pai.kit.todos.TodoIdentity
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoSection
import com.frederikberg.pai.todos.TodoRowItem
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.todos.todoIcon
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiFab
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.RowMark
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.rememberReorderState
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import java.time.LocalDate

/** What a page draws; the route fills it from the store. */
data class TodosPageUi(
    val title: String,
    val identity: TodoIdentity? = null,
    val sections: List<TodoSection> = emptyList(),
    /** Null while the page was not read yet and for a page of days, which has no one number. */
    val count: Int? = null,
    val loaded: Boolean = false,
    val failed: Boolean = false,
    /** Not one of the person's pages. */
    val missing: Boolean = false,
    /** The server has more rows after these. */
    val more: Boolean = false,
    val refreshing: Boolean = false,
    val queued: Int = 0,
    val canAdd: Boolean = false,
    val readOnlyList: Boolean = false,
    /** Today's page: its empty state and its words differ. */
    val today: Boolean = false,
    /** A list, whose rows can be arranged. */
    val list: Boolean = false,
    /** A view of the person's, which can be edited. */
    val view: Boolean = false,
    /** Whether several of its todos can be chosen. */
    val selects: Boolean = true,
    val desk: List<DeskRow> = emptyList(),
    val deskOpen: Boolean = false,
    val arranging: Boolean = false,
    val folded: Set<String> = emptySet(),
    /** The chosen todos; null while nothing is being chosen. */
    val selected: Set<String>? = null,
    val canChange: (TodoRow) -> Boolean = { true },
)

/** What a page can be asked for. */
data class TodosPageActions(
    val onBack: () -> Unit = {},
    val onTitle: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onTick: (TodoRow) -> Unit = {},
    val onOpen: (TodoRow) -> Unit = {},
    val onAdd: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onFold: (section: String) -> Unit = {},
    val onSelect: (TodoRow?) -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onSelectEnd: () -> Unit = {},
    val onBulk: (BulkButton) -> Unit = {},
    val onOrder: () -> Unit = {},
    val onEditView: () -> Unit = {},
    val onSettings: () -> Unit = {},
    val onHelp: () -> Unit = {},
    val onDesk: () -> Unit = {},
    val onArrange: () -> Unit = {},
    val onClearDone: () -> Unit = {},
    /** Puts the place [key] of the desk behind [after]; on top when that is null. */
    val onDeskMove: (key: String, after: String?) -> Unit = { _, _ -> },
    /** Adds a todo on the desk behind the place [after]. */
    val onAddToDesk: (after: String?) -> Unit = {},
    val onNewSection: () -> Unit = {},
    val onRemoveSection: (key: String) -> Unit = {},
)

/**
 * A page of todos: a view, a list or a tag. [days] draws the rows instead where the page is one of days (Upcoming, the
 * Logbook); everything around them stays the same.
 */
@Composable
fun TodosPageScreen(
    ui: TodosPageUi,
    look: TodoRowLook,
    acts: TodosPageActions,
    modifier: Modifier = Modifier,
    days: (@Composable (PaddingValues) -> Unit)? = null,
) {
    val selecting = ui.selected != null
    PaiScaffold(
        modifier = modifier.testTag(TodosTags.PAGE),
        topBar = { PageBar(ui, acts) },
        bottomBar =
            ui.selected?.let { chosen ->
                ({ SelectionBar(chosen.size, acts.onBulk, acts.onSelectAll, acts.onSelectEnd) })
            },
        containerColor = PaiColors.current.bg,
        fab =
            if (ui.canAdd && !selecting && !ui.missing) {
                (
                    {
                        PaiFab(
                            PaiIcons.add,
                            stringResource(R.string.todos_add),
                            acts.onAdd,
                            Modifier.testTag(TodosTags.ADD),
                        )
                    }
                )
            } else {
                null
            },
    ) { free ->
        PaiRefresh(ui.refreshing, acts.onRefresh) {
            if (days != null) days(free) else PageRows(ui, look, acts, free)
        }
    }
}

@Composable
private fun PageBar(
    ui: TodosPageUi,
    acts: TodosPageActions,
) {
    FirstScreenBar(
        title = ui.title,
        written = true,
        onBack = acts.onBack,
        leadingIcon =
            ui.identity?.let { look ->
                ({ PaiIcon(todoIcon(look.icon), null, tint = look.color.onPage, size = 28.dp) })
            },
        onTitle = acts.onTitle,
        count = ui.count?.let { pluralStringResource(R.plurals.todos_open, it, it) },
    ) {
        AppHeaderActions(
            before = {
                PaiIconButton(PaiIcons.search, stringResource(R.string.todos_search_title), acts.onSearch)
            },
            after = {
                MoreButton(Modifier.testTag(TodosTags.MORE)) {
                    if (ui.selects) {
                        Item(stringResource(R.string.todos_select), PaiIcons.checkCircle) { acts.onSelect(null) }
                    }
                    if (ui.list) Item(stringResource(R.string.todos_order), PaiIcons.swapHoriz, onClick = acts.onOrder)
                    if (ui.view) {
                        Item(
                            stringResource(R.string.todos_edit_view),
                            PaiIcons.edit,
                            onClick = acts.onEditView,
                        )
                    }
                    Item(stringResource(R.string.todos_settings_title), Sign.Settings.icon, onClick = acts.onSettings)
                    Item(stringResource(R.string.todos_help), Sign.Help.icon, onClick = acts.onHelp)
                    ReportProblem()
                }
            },
        )
    }
}

@Composable
private fun PageRows(
    ui: TodosPageUi,
    look: TodoRowLook,
    acts: TodosPageActions,
    free: PaddingValues,
) {
    val list = rememberLazyListState()
    // The order under the finger; the store's own takes over again as soon as it changes.
    var arranged by remember(ui.desk) { mutableStateOf(ui.desk) }
    var moved by remember { mutableStateOf<Any?>(null) }
    val drag =
        rememberReorderState(
            list,
            canMove = { from, over -> listOf(from, over).all { it.toString().startsWith(DESK) } },
            onDropped = {
                val at = arranged.indexOfFirst { DESK + it.key == moved }
                if (at >= 0 && arranged != ui.desk) acts.onDeskMove(arranged[at].key, arranged.getOrNull(at - 1)?.key)
            },
        ) { from, over ->
            moved = from
            val a = arranged.indexOfFirst { DESK + it.key == from }
            val b = arranged.indexOfFirst { DESK + it.key == over }
            if (a >= 0 && b >= 0) arranged = arranged.toMutableList().apply { add(b, removeAt(a)) }
        }
    // Beside the open desk of today's page a todo stands once: on the desk.
    val apart = ui.today && ui.deskOpen
    val sections =
        if (!apart) ui.sections else ui.sections.map { s -> s.copy(rows = s.rows.filterNot { it.todo.onDesk }) }
    val onDesk = if (apart) ui.sections.sumOf { s -> s.rows.count { it.todo.onDesk } } else 0
    val empty = sections.all { it.rows.isEmpty() }

    // What comes in above the first row (the desk's first answer, a new todo) shows while the reader is at the top; the
    // list by itself would hold the row it had there and leave the new one out of sight above it.
    val head =
        listOf(
            ui.queued > 0,
            ui.desk.isEmpty(),
            sections
                .firstOrNull { it.rows.isNotEmpty() }
                ?.rows
                ?.first()
                ?.todo
                ?.id,
        )
    val shownHead = remember { mutableStateOf(head) }
    SideEffect {
        if (shownHead.value != head) {
            shownHead.value = head
            if (list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0) list.requestScrollToItem(0)
        }
    }

    LaunchedEffect(list, ui.more) {
        if (!ui.more) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.run { totalItemsCount - (visibleItemsInfo.lastOrNull()?.index ?: 0) } }
            .collect { if (it <= AHEAD) acts.onMore() }
    }
    LazyColumn(Modifier.fillMaxSize().testTag(TodosTags.LIST), list, contentPadding = free) {
        if (ui.queued > 0) {
            item(key = "queued") { Note(pluralStringResource(R.plurals.todos_waiting, ui.queued, ui.queued)) }
        }
        if (ui.readOnlyList) item(key = "read-only") { Note(stringResource(R.string.todos_read_only)) }
        if (ui.desk.isNotEmpty() || ui.deskOpen) desk(arranged, ui, look, acts, drag)
        when {
            ui.missing ->
                item(key = "missing") {
                    EmptyState(Sign.Todos.icon, stringResource(R.string.todos_page_missing), "")
                }
            ui.failed && empty -> item(key = "failed") { Failed(acts) }
            !ui.loaded && empty -> item(key = "loading") { LoadingText() }
            empty && onDesk == 0 -> item(key = "empty") { Empty(ui, acts) }
            else ->
                sections.forEachIndexed { index, section ->
                    rows(section, index, sections, ui, look, acts)
                }
        }
        if (onDesk > 0) {
            item(key = "on-desk") { Note(pluralStringResource(R.plurals.todos_more_on_desk, onDesk, onDesk)) }
        }
    }
}

/** How many rows before the end the next ones are asked for. */
private const val AHEAD = 20

private fun LazyListScope.rows(
    section: TodoSection,
    index: Int,
    sections: List<TodoSection>,
    ui: TodosPageUi,
    look: TodoRowLook,
    acts: TodosPageActions,
) {
    if (section.rows.isEmpty()) return
    val name = section.key.ifEmpty { "rest" }
    val named = section.label != null || (section.key.isEmpty() && sections.any { it.key.isNotEmpty() } && index > 0)
    val folded = named && name in ui.folded
    if (named) {
        item(key = "section-$name") { SectionHead(section, folded, look, Modifier.animateItem()) { acts.onFold(name) } }
    }
    if (folded) return
    itemsIndexedByKey(section) { at, row ->
        val chosen = ui.selected?.let { row.todo.id in it }
        TodoRowItem(
            row,
            look,
            canTick = ui.canChange(row),
            onTick = { acts.onTick(row) },
            onOpen = { if (chosen != null) acts.onSelect(row) else acts.onOpen(row) },
            onLongPress = { acts.onSelect(row) },
            selected = chosen,
            // When the tick grace ends, the ticked rows fade out and the rest move up.
            modifier = Modifier.animateItem().hairlineAbove(at > 0),
        )
    }
}

/** A todo with two tags stands in both their sections, so its key names the section too. */
private fun LazyListScope.itemsIndexedByKey(
    section: TodoSection,
    row: @Composable LazyItemScope.(Int, TodoRow) -> Unit,
) = items(section.rows.size, key = { "${section.key}/${section.rows[it].todo.id}" }) { row(it, section.rows[it]) }

@Composable
private fun SectionHead(
    section: TodoSection,
    folded: Boolean,
    look: TodoRowLook,
    modifier: Modifier,
    onFold: () -> Unit,
) {
    val context = LocalContext.current
    val day = runCatching { LocalDate.parse(section.key) }.getOrNull()
    val words =
        day?.let { TodoWords.day(context, it, look.today) } ?: section.label ?: stringResource(R.string.todos_rest)
    SectionLabel(
        words,
        modifier.clickable(role = Role.Button, onClick = onFold),
        inset = 16.dp,
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${section.rows.count { !it.done }}", style = PaiType.meta, color = PaiColors.current.on3)
                RowMark(if (folded) RowOpens.Place else RowOpens.Here(true))
            }
        },
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun Failed(acts: TodosPageActions) {
    EmptyState(
        PaiIcons.cloud,
        stringResource(R.string.todos_load_failed),
        stringResource(R.string.todos_load_failed_text),
        action = NoticeAction(stringResource(R.string.todos_retry), acts.onRefresh),
    )
}

@Composable
private fun Empty(
    ui: TodosPageUi,
    acts: TodosPageActions,
) {
    val add = NoticeAction(stringResource(R.string.todos_add_hint), acts.onAdd).takeIf { ui.canAdd }
    if (ui.today) {
        EmptyState(
            PaiIcons.wbSunny,
            stringResource(R.string.todos_empty_today),
            stringResource(R.string.todos_empty_today_text),
            hue = PaiHue.Amber,
            action = add,
        )
    } else {
        EmptyState(
            Sign.Todos.icon,
            stringResource(R.string.todos_empty),
            stringResource(R.string.todos_empty_text),
            hue = PaiHue.Green,
            action = add,
        )
    }
}
