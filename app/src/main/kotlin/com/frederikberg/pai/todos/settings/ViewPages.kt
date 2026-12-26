package com.frederikberg.pai.todos.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoView
import com.frederikberg.pai.contract.TodoViewDefaults
import com.frederikberg.pai.kit.todos.QueryReading
import com.frederikberg.pai.kit.todos.Settled
import com.frederikberg.pai.kit.todos.TagColors
import com.frederikberg.pai.kit.todos.TodoColor
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.kit.todos.TodoPosition
import com.frederikberg.pai.kit.todos.ViewFilter
import com.frederikberg.pai.kit.todos.ViewForm
import com.frederikberg.pai.kit.todos.deleteView
import com.frederikberg.pai.kit.todos.form
import com.frederikberg.pai.kit.todos.moveView
import com.frederikberg.pai.kit.todos.saveView
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.todos.pick.TagSheet
import com.frederikberg.pai.todos.todoIcon
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.ReorderHandle
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.rememberReorderState
import com.frederikberg.pai.ui.kit.reorderable
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** Every view in the person's order: a tap edits one, the star makes it a favourite, the handle moves it. */
@Composable
internal fun ViewsPage(
    at: Arranging,
    nav: AppNavigator,
) {
    val found by at.browse.state.collectAsState()
    LaunchedEffect(at.browse) { at.browse.loadCounts() }
    val views =
        remember(at.me) {
            at.me
                ?.views
                .orEmpty()
                .sortedBy { it.rank }
        }
    var arranged by remember(views) { mutableStateOf(views) }
    var moved by remember { mutableStateOf<Any?>(null) }
    val colors = remember(at.me) { TagColors(at.me?.tags.orEmpty()) }
    val list = rememberLazyListState()
    val drag =
        rememberReorderState(
            list,
            canMove = { from, over -> listOf(from, over).all { key -> arranged.any { it.id == key } } },
            onDropped = {
                val index = arranged.indexOfFirst { it.id == moved }
                if (index >= 0 && arranged != views) {
                    val before = arranged.getOrNull(index - 1)
                    at.store.moveView(
                        arranged[index],
                        before?.let { TodoPosition.After(it.id) } ?: TodoPosition.First,
                    )
                }
            },
        ) { from, over ->
            moved = from
            val a = arranged.indexOfFirst { it.id == from }
            val b = arranged.indexOfFirst { it.id == over }
            if (a >= 0 && b >= 0) arranged = arranged.toMutableList().apply { add(b, removeAt(a)) }
        }
    val new = { nav.open(Route.TodosSettings("views/new")) }
    PaiScaffold(
        topBar = {
            PushedBar(stringResource(R.string.todos_views), nav::back, actions = {
                PaiIconButton(
                    PaiIcons.add,
                    stringResource(R.string.todos_view_new),
                    new,
                    Modifier.testTag(TodosTags.ADD),
                )
            })
        },
    ) { free ->
        LazyColumn(Modifier.fillMaxSize().testTag(TodosTags.ARRANGE), list, contentPadding = free) {
            item(key = "text") {
                androidx.compose.foundation.layout.Box(Modifier.sheetMargin()) {
                    if (at.me == null) NotRead(at.retry) else Explained(stringResource(R.string.todos_views_text))
                }
            }
            items(arranged, key = { it.id }) { view ->
                val look = TodoLook.of(view, colors)
                PaiRow(
                    view.name,
                    Modifier
                        .animateItem()
                        .reorderable(drag, view.id)
                        .hairlineAbove(view.id != arranged.first().id)
                        .testTag(TodosTags.settings(view.id)),
                    leading = { PaiIcon(todoIcon(look.icon), null, tint = look.color.onPage) },
                    second = found.broken[view.id],
                    trailing = {
                        androidx.compose.foundation.layout.Row {
                            PaiIconButton(
                                if (view.pinned) PaiIcons.starFill else PaiIcons.star,
                                stringResource(
                                    if (view.pinned) R.string.todos_unfavourite else R.string.todos_favourite,
                                ),
                                { at.store.saveView(view.id, view.form().copy(pinned = !view.pinned), view) },
                                tint = if (view.pinned) PaiColors.current.amber.solid else PaiColors.current.on3,
                            )
                            ReorderHandle(drag, view.id, view.name)
                        }
                    },
                    onClick = { nav.open(Route.TodosSettings("views/${view.id}")) },
                )
            }
        }
    }
}

private val FORM =
    listSaver<ViewForm, String?>(
        { listOf(it.name, it.query, it.icon, it.color, it.group, it.sort, it.pinned.toString()) },
        { ViewForm(it[0].orEmpty(), it[1].orEmpty(), it[2], it[3], it[4]!!, it[5]!!, it[6].toBoolean()) },
    )

/**
 * One view, or a new one when [id] is null, which may start with the [name] and [query] of a search. Nothing is sent
 * before Save; a refusal stands on the page with everything still there, and leaving with changes asks.
 */
@Composable
internal fun ViewPage(
    at: Arranging,
    id: String?,
    name: String?,
    query: String?,
    nav: AppNavigator,
) {
    val view = at.me?.views?.firstOrNull { it.id == id }
    if (at.me == null || (id != null && view == null)) {
        ArrangePage(stringResource(R.string.todos_view), nav::back, ready = at.me != null, retry = at.retry) {
            Explained(stringResource(R.string.todos_view_gone))
        }
    } else {
        ViewEditor(at, view, ViewForm(name.orEmpty(), query.orEmpty()), nav)
    }
}

private enum class ViewAsk { Color, Icon, List, Tags, Days, Group, Sort, Discard }

@Composable
private fun ViewEditor(
    at: Arranging,
    view: TodoView?,
    fresh: ViewForm,
    nav: AppNavigator,
) {
    // What the form began with, so a change arriving meanwhile is not taken for the person's.
    val start by rememberSaveable(stateSaver = FORM) { mutableStateOf(view?.form() ?: fresh) }
    var form by rememberSaveable(stateSaver = FORM) { mutableStateOf(start) }
    val newId = rememberSaveable { UUID.randomUUID().toString() }
    val nameField = rememberTextFieldState(start.name)
    val queryField = rememberTextFieldState(start.query)
    val lists =
        at.me
            ?.lists
            .orEmpty()
            .filterNot { it.archived }
    var words by rememberSaveable { mutableStateOf(ViewFilter.of(start.query, lists) == null) }
    var asking by rememberSaveable { mutableStateOf<ViewAsk?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refusal by rememberSaveable { mutableStateOf<String?>(null) }
    var reading by remember { mutableStateOf<QueryReading>(QueryReading.Unknown) }
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    val context = LocalContext.current
    val now = form.copy(name = nameField.text.toString(), query = queryField.text.toString())
    val changed = now != start
    val filter = ViewFilter.of(now.query, lists)
    // The days ahead and the logbook are drawn by day whatever they are grouped by.
    val plain = view == null || view.isPlainList
    val look =
        TodoLook.of(
            (
                view ?: TodoView(
                    "",
                    "",
                )
            ).copy(name = now.name, query = now.query, icon = now.icon, display = display(now.color)),
            TagColors(at.me?.tags.orEmpty()),
        )

    LaunchedEffect(now.query, words) {
        reading = QueryReading.Unknown
        if (!words || now.query.isBlank()) return@LaunchedEffect
        delay(READ_AFTER_MS)
        reading = at.browse.read(now.query)
    }

    fun leave() {
        if (changed) asking = ViewAsk.Discard else nav.back()
    }

    fun filter(change: (ViewFilter) -> ViewFilter) {
        filter?.let { queryField.setTextAndPlaceCursorAtEnd(change(it).query) }
    }

    fun offer(
        id: String,
        saved: TodoView,
        defaults: TodoViewDefaults,
    ) = at.graph.notices.show(
        resources.getString(
            R.string.todos_defaults_offer,
            saved.name,
            defaultWords(defaults) {
                TodoWords.horizon(context, it)
            },
        ),
        resources.getString(R.string.todos_defaults_take),
    ) { at.store.saveView(id, saved.form(), saved, defaults) }

    fun send(change: String, then: (Settled) -> Unit) {
        busy = true
        refusal = null
        scope.launch {
            when (val how = at.store.settle(change)) {
                is Settled.Refused -> {
                    at.store.noticeShown()
                    refusal = how.words
                }
                else -> {
                    if (how == Settled.Waiting) at.graph.notices.show(resources.getString(R.string.todos_saved_here))
                    then(how)
                    withContext(Dispatchers.Main) { nav.back() }
                }
            }
            busy = false
        }
    }

    fun save() {
        val id = view?.id ?: newId
        send(at.store.saveView(id, now, view)) { how ->
            val proposed =
                ((how as? Settled.Taken)?.answer)
                    ?.results
                    ?.firstOrNull()
                    ?.defaults
                    ?.takeIf { it != TodoViewDefaults() && (view == null || view.defaults == TodoViewDefaults()) }
            when {
                proposed != null -> {
                    val saved =
                        (
                            view ?: TodoView(
                                id,
                                "",
                            )
                        ).copy(
                            name = now.name,
                            query = now.query,
                            groupBy = now.group,
                            sort = now.sort,
                            pinned = now.pinned,
                            icon = now.icon,
                            display = display(now.color),
                        )
                    offer(id, saved, proposed)
                }
                view == null && how is Settled.Taken ->
                    at.graph.notices.show(
                        resources.getString(R.string.todos_view_saved, now.name.trim()),
                        resources.getString(R.string.todos_view_open),
                    ) { nav.open(Route.TodosPage("v/$id")) }
            }
        }
    }
    BackHandler(changed) { leave() }
    ArrangePage(
        view?.name ?: stringResource(R.string.todos_view_new),
        ::leave,
        bottomBar = {
            PaiButton(
                stringResource(R.string.todos_save),
                ::save,
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).testTag(TodosTags.SAVE),
                enabled =
                    now.name.isNotBlank() && !busy && reading !is QueryReading.Bad && (view == null || changed),
            )
        },
    ) {
        PaiField(
            nameField,
            stringResource(R.string.todos_view_name_hint),
            Modifier.testTag(TodosTags.NAME),
            label = stringResource(R.string.todos_name),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        refusal?.let {
            NoticeCard(
                it,
                Modifier.padding(top = 12.dp),
                title = stringResource(R.string.todos_view_failed),
                hue = PaiHue.Red,
            )
        }
        PaiGroup(Modifier.padding(top = 12.dp)) {
            LookRows(look, { asking = ViewAsk.Color }, { asking = ViewAsk.Icon })
            PaiSwitchRow(
                stringResource(R.string.todos_favourite_switch),
                form.pinned,
                { form = form.copy(pinned = it) },
                leading = { PaiIcon(PaiIcons.star, null) },
                second = stringResource(R.string.todos_favourite_text),
            )
        }
        if (plain) {
            SectionLabel(stringResource(R.string.todos_shows), inset = 4.dp)
            if (filter != null && !words) {
                PaiGroup {
                    choice(
                        R.string.todos_shows_list,
                        Sign.Todos.icon,
                        lists.firstOrNull { it.id == filter.list }?.name
                            ?: stringResource(R.string.todos_shows_all_lists),
                    ) { asking = ViewAsk.List }
                    choice(
                        R.string.todos_tags,
                        PaiIcons.sell,
                        filter.tags.joinToString().ifEmpty {
                            stringResource(R.string.todos_shows_any_tag)
                        },
                    ) {
                        asking =
                            ViewAsk.Tags
                    }
                    choice(R.string.todos_shows_days, PaiIcons.calendarMonth, daysWords(filter.days)) {
                        asking =
                            ViewAsk.Days
                    }
                }
                PaiButton(stringResource(R.string.todos_shows_words), { words = true }, style = PaiButtonStyle.Text)
            } else {
                PaiField(
                    queryField,
                    stringResource(R.string.todos_shows_words_hint),
                    Modifier.testTag(TodosTags.QUERY),
                    error = (reading as? QueryReading.Bad)?.words,
                    singleLine = false,
                    textStyle = PaiType.mono,
                    keyboardOptions =
                        KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                )
                Explained(stringResource(R.string.todos_shows_words_text))
                if (filter != null) {
                    PaiButton(
                        stringResource(R.string.todos_shows_choose),
                        { words = false },
                        style = PaiButtonStyle.Text,
                    )
                }
            }
            SectionLabel(stringResource(R.string.todos_arranged), inset = 4.dp)
            PaiGroup {
                choice(R.string.todos_group_by, PaiIcons.formatListBulleted, groupWords(form.group)) {
                    asking =
                        ViewAsk.Group
                }
                choice(R.string.todos_sort_by, PaiIcons.unfoldMore, sortWords(form.sort)) { asking = ViewAsk.Sort }
            }
        }
        view?.defaults?.takeIf { it != TodoViewDefaults() }?.let {
            Explained(
                stringResource(R.string.todos_defaults_are, defaultWords(it) { h -> TodoWords.horizon(context, h) }),
            )
        }
        if (view != null && view.builtin == null) {
            PaiButton(
                stringResource(R.string.todos_view_delete),
                {
                    val change = at.store.deleteView(view)
                    send(change) { at.said(resources.getString(R.string.todos_view_deleted, view.name), change) }
                },
                Modifier.fillMaxWidth().padding(top = 20.dp).testTag(TodosTags.DELETE),
                style = PaiButtonStyle.Danger,
                enabled = !busy,
            )
            Explained(stringResource(R.string.todos_view_delete_text))
        }
    }
    val close = { asking = null }
    when (asking) {
        ViewAsk.Color ->
            ColorSheet(TodoColor.stored(form.color), stringResource(R.string.todos_colour_auto), {
                form =
                    form.copy(color = it?.key)
            }, close)
        ViewAsk.Icon ->
            IconSheet(form.icon, look.color, stringResource(R.string.todos_symbol_auto_view), {
                form =
                    form.copy(icon = it)
            }, close)
        ViewAsk.List ->
            ChoiceSheet(
                stringResource(R.string.todos_shows_list),
                listOf<Pair<String?, String>>(null to stringResource(R.string.todos_shows_all_lists)) +
                    lists.map { it.id to it.name },
                filter?.list,
                { list -> filter { it.copy(list = list) } },
                close,
            )
        ViewAsk.Tags ->
            TagSheet(
                at.me
                    ?.tags
                    .orEmpty()
                    .filter {
                        filter?.list == null || it.listId == filter.list
                    }.map { it.name }
                    .distinctBy { it.lowercase() }
                    .sortedBy { it.lowercase() },
                filter?.tags.orEmpty().toSet(),
                TagColors(at.me?.tags.orEmpty()),
                { add, remove -> filter { it.copy(tags = (it.tags + add).distinct() - remove) } },
                close,
            )
        ViewAsk.Days ->
            ChoiceSheet(
                stringResource(R.string.todos_shows_days),
                ViewFilter.Days.entries.map {
                    it to daysWords(it)
                },
                filter?.days,
                { days ->
                    filter {
                        it.copy(
                            days =
                                days ?: ViewFilter.Days.Any,
                        )
                    }
                },
                close,
            )
        ViewAsk.Group ->
            ChoiceSheet(stringResource(R.string.todos_group_by), GROUPS.map { it to groupWords(it) }, form.group, {
                form =
                    form.copy(group = it)
            }, close)
        ViewAsk.Sort ->
            ChoiceSheet(
                stringResource(R.string.todos_sort_by),
                (SORTS + form.sort).distinct().map {
                    it to sortWords(it)
                },
                form.sort,
                {
                    form =
                        form.copy(sort = it)
                },
                close,
            )
        ViewAsk.Discard ->
            PaiDialog(
                stringResource(R.string.todos_discard_title),
                stringResource(R.string.todos_discard_text),
                stringResource(R.string.todos_discard),
                stringResource(R.string.todos_keep_editing),
                {
                    close()
                    nav.back()
                },
                close,
            )
        null -> Unit
    }
}

private const val READ_AFTER_MS = 400L

private fun display(color: String?) =
    kotlinx.serialization.json.JsonObject(
        color?.let { mapOf("color" to kotlinx.serialization.json.JsonPrimitive(it)) }.orEmpty(),
    )

@Composable
private fun choice(
    title: Int,
    icon: Int,
    value: String,
    onClick: () -> Unit,
) = PaiRow(
    stringResource(title),
    leading = { PaiIcon(icon, null) },
    value = value,
    opens = RowOpens.Place,
    onClick = onClick,
)

@Composable
private fun daysWords(days: ViewFilter.Days) =
    stringResource(
        when (days) {
            ViewFilter.Days.Any -> R.string.todos_days_any
            ViewFilter.Days.Today -> R.string.todos_days_today
            ViewFilter.Days.Week -> R.string.todos_days_week
            ViewFilter.Days.None -> R.string.todos_days_none
        },
    )

private val GROUPS = listOf("none", "horizon", "tag", "list", "when", "deadline")

@Composable
private fun groupWords(group: String) =
    when (group) {
        "none" -> stringResource(R.string.todos_group_none)
        "horizon" -> stringResource(R.string.todos_group_horizon)
        "tag" -> stringResource(R.string.todos_group_tag)
        "list" -> stringResource(R.string.todos_list)
        "when" -> stringResource(R.string.todos_day)
        "deadline" -> stringResource(R.string.todos_deadline)
        else -> group
    }

private val SORTS = listOf("hand", "when", "deadline", "-created")

@Composable
private fun sortWords(sort: String) =
    when (sort) {
        "hand" -> stringResource(R.string.todos_sort_hand)
        "when" -> stringResource(R.string.todos_day)
        "deadline" -> stringResource(R.string.todos_deadline)
        "-created" -> stringResource(R.string.todos_sort_newest)
        else -> stringResource(R.string.todos_sort_other)
    }

/** What a view gives its new todos: its tags and how soon they are due. */
private fun defaultWords(
    defaults: TodoViewDefaults,
    horizon: (com.frederikberg.pai.contract.TodoHorizon) -> String,
): String =
    (defaults.tags.orEmpty().map { "#$it" } + listOfNotNull(defaults.horizon?.let(horizon))).joinToString()
