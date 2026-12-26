package com.frederikberg.pai.todos.browse

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoView
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.DayRow
import com.frederikberg.pai.kit.todos.DaySection
import com.frederikberg.pai.kit.todos.DaySpan
import com.frederikberg.pai.kit.todos.TodoDays
import com.frederikberg.pai.todos.Tick
import com.frederikberg.pai.todos.TodoRowItem
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.rememberTodoActions
import com.frederikberg.pai.todos.todoBrowseStore
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

/**
 * The rows of a view of days inside its page: the days ahead (`layout` agenda) or what is done (log). [padding] is the
 * room to leave free at the end of the list, [onOpen] opens a todo's sheet. While [selected] is not null a press on a
 * row of the days ahead chooses it with [onSelect]; the logbook chooses nothing.
 */
@Composable
fun TodoDaysList(
    graph: AppGraph,
    connection: Connection,
    view: TodoView,
    padding: PaddingValues,
    selected: Set<String>? = null,
    onSelect: (Todo) -> Unit = {},
    onOpen: (Todo) -> Unit,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val browse = remember(graph, connection) { graph.todoBrowseStore(connection) }
    val state by store.state.collectAsState()
    val read by browse.state.collectAsState()
    val actions = rememberTodoActions(graph, connection)
    val scope = rememberCoroutineScope()
    val reopened = LocalResources.current.getString(R.string.todos_reopened)
    val ahead = view.layout == "agenda"

    suspend fun load() = if (ahead) browse.loadAhead() else browse.loadLogbook()
    // Whatever was changed, here or elsewhere, moves the person's place in the feed. Rows hold still while ticking.
    LaunchedEffect(ahead, state.me?.seq, state.keyOnPhone, state.ticked.isEmpty()) {
        if (state.ticked.isEmpty()) load()
    }
    val me = state.me
    val look = remember(me) { TodoRowLook.of(me) }
    val sections =
        if (ahead) {
            read.ahead?.let {
                TodoDays.upcoming(
                    it.days,
                    it.late,
                    state,
                    look.today,
                    WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek,
                )
            }
        } else {
            read.logbook?.let { TodoDays.logbook(it, state) }
        }
    val lists = me?.lists.orEmpty().associateBy { it.id }
    TodoDaysContent(
        sections,
        look,
        ahead = ahead,
        failed = if (ahead) read.aheadFailed else read.logbookFailed,
        more = !ahead && read.logbook?.nextCursor != null,
        zone = remember(me?.prefs?.timezone) { zoneOf(me?.prefs?.timezone) },
        padding = padding,
        selected = selected,
        canChange = { lists[it.listId]?.canChange == true },
        onTick = { row ->
            if (ahead) {
                actions.tick(row.row.todo)
            } else {
                actions.said(reopened, store.reopen(row.row.todo))
            }
        },
        onOpen = onOpen,
        onSelect = onSelect,
        onRetry = { scope.launch { load() } },
        onMore = { scope.launch { browse.loadMoreLogbook() } },
    )
}

internal fun zoneOf(name: String?): ZoneId = runCatching { ZoneId.of(name) }.getOrDefault(ZoneId.systemDefault())

@Composable
internal fun TodoDaysContent(
    sections: List<DaySection>?,
    look: TodoRowLook,
    ahead: Boolean,
    failed: Boolean,
    more: Boolean,
    zone: ZoneId,
    padding: PaddingValues,
    selected: Set<String>?,
    canChange: (Todo) -> Boolean,
    onTick: (DayRow) -> Unit,
    onOpen: (Todo) -> Unit,
    onSelect: (Todo) -> Unit,
    onRetry: () -> Unit,
    onMore: () -> Unit,
) {
    val list = rememberLazyListState()
    LaunchedEffect(list, more, sections?.size) {
        if (!more) return@LaunchedEffect
        snapshotFlow { list.layoutInfo.run { totalItemsCount - (visibleItemsInfo.lastOrNull()?.index ?: 0) } }
            .collect { if (it <= ROWS_AHEAD) onMore() }
    }
    LazyColumn(Modifier.fillMaxSize().testTag(TodosTags.DAYS), list, contentPadding = padding) {
        when {
            sections == null && failed ->
                item(key = "failed") {
                    EmptyState(
                        PaiIcons.cloud,
                        stringResource(R.string.todos_load_failed),
                        stringResource(R.string.todos_load_failed_text),
                        action = NoticeAction(stringResource(R.string.todos_retry), onRetry),
                    )
                }
            sections == null -> item(key = "loading") { LoadingText() }
            sections.isEmpty() ->
                item(key = "empty") {
                    EmptyState(
                        if (ahead) PaiIcons.calendarMonth else PaiIcons.taskAlt,
                        stringResource(if (ahead) R.string.todos_ahead_empty else R.string.todos_log_empty),
                        stringResource(if (ahead) R.string.todos_ahead_empty_text else R.string.todos_log_empty_text),
                        hue = if (ahead) PaiHue.Rose else PaiHue.Green,
                    )
                }
            else ->
                sections.forEach { section ->
                    item(key = "head/${section.span}") {
                        DayHeading(section, look, count = !ahead, Modifier.animateItem())
                    }
                    rows(section) { first, row ->
                        val modifier = Modifier.animateItem().hairlineAbove(!first)
                        when {
                            row.ghost -> GhostRow(row, modifier, onOpen)
                            row.entry != null ->
                                LogRow(row, zone, canChange(row.row.todo), modifier, { onTick(row) }, onOpen)
                            else -> {
                                val todo = row.row.todo
                                TodoRowItem(
                                    row.row,
                                    look.copy(
                                        day = (section.span as? DaySpan.Day)?.date,
                                        countLate = section.span == DaySpan.Late,
                                    ),
                                    canTick = canChange(todo),
                                    onTick = { onTick(row) },
                                    onOpen = { if (selected != null) onSelect(todo) else onOpen(todo) },
                                    onLongPress = { onSelect(todo) },
                                    selected = selected?.let { todo.id in it },
                                    modifier = modifier,
                                )
                            }
                        }
                    }
                }
        }
    }
}

private const val ROWS_AHEAD = 12

private fun LazyListScope.rows(
    section: DaySection,
    row: @Composable LazyItemScope.(first: Boolean, DayRow) -> Unit,
) = items(section.rows, key = { "${section.span}/${it.key}" }) { row(it === section.rows.first(), it) }

@Composable
private fun DayHeading(
    section: DaySection,
    look: TodoRowLook,
    count: Boolean,
    modifier: Modifier,
) {
    val words = section.span.words(LocalContext.current, look.today)
    if (section.span == DaySpan.Late) {
        // The one heading that says something is wrong.
        Row(
            modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                words,
                style = PaiType.label,
                color = PaiColors.current.red.text,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            Text("${section.rows.size}", style = PaiType.meta, color = PaiColors.current.red.text)
        }
    } else {
        SectionLabel(
            words,
            modifier,
            inset = 16.dp,
            trailing = {
                if (count) Text("${section.rows.size}", style = PaiType.meta, color = PaiColors.current.on3)
            },
        )
    }
}

internal fun DaySpan.words(
    context: Context,
    today: LocalDate,
): String {
    fun format(
        skeleton: String,
        date: LocalDate,
    ) = DateTimeFormatter
        .ofPattern(
            DateFormat.getBestDateTimePattern(
                Locale.getDefault(),
                if (date.year == today.year) skeleton else skeleton + "y",
            ),
        ).format(date)
    return when (this) {
        DaySpan.Late -> context.getString(R.string.todos_late)
        DaySpan.Someday -> context.getString(R.string.todos_someday)
        is DaySpan.Week -> context.getString(R.string.todos_week_of, format("dMMM", from))
        is DaySpan.Month -> format("LLLL", month.atDay(1))
        is DaySpan.Day ->
            if (date in today.minusDays(1)..today.plusDays(1)) {
                PaiTime.day(context, date, today)
            } else {
                format("EEEdMMM", date)
            }
    }
}

/** A later turn of a repeating todo: it is only there to be seen. */
@Composable
private fun GhostRow(
    row: DayRow,
    modifier: Modifier,
    onOpen: (Todo) -> Unit,
) = PaiRow(
    row.row.title,
    modifier,
    leading = {
        PaiIcon(PaiIcons.repeat, stringResource(R.string.todos_comes_again), tint = PaiColors.current.on3)
    },
    titleStyle = PaiType.body.copy(color = PaiColors.current.on2),
    atFirstLine = true,
    onClick = { onOpen(row.row.todo) },
)

@Composable
private fun LogRow(
    row: DayRow,
    zone: ZoneId,
    canChange: Boolean,
    modifier: Modifier,
    onReopen: () -> Unit,
    onOpen: (Todo) -> Unit,
) {
    val entry = row.entry ?: return
    val todo = row.row.todo
    val at = runCatching { OffsetDateTime.parse(entry.at).toInstant() }.getOrNull()
    val how =
        when (entry.kind) {
            "dropped" -> stringResource(R.string.todos_log_dropped)
            "skipped" -> stringResource(R.string.todos_log_skipped)
            else -> null
        }
    val who =
        entry.byLabel.takeIf { !entry.byYou && it.isNotBlank() }?.let {
            stringResource(
                R.string.todos_log_by,
                it,
            )
        }
    val time = at?.let { PaiTime.clock(LocalContext.current, it, zone) }
    // Beside a title in large text the time would leave it too little room.
    val below = isLargeText()
    PaiRow(
        row.row.title,
        modifier.testTag(TodosTags.row(entry.completionId)),
        // A repeating todo stays open after a turn is done, so there is nothing to take back here.
        leading = {
            val open = todo.status.isOpen
            Tick(row.row.copy(done = !open || todo.repeat != null), enabled = canChange && !open, onReopen)
        },
        second = listOfNotNull(time.takeIf { below }, how, who).joinToString(" · ").ifEmpty { null },
        value = time.takeUnless { below },
        titleIcon = if (row.row.encrypted) PaiIcons.lock else null,
        titleLines = 3,
        atFirstLine = true,
        onClick = { onOpen(todo) },
    )
}
