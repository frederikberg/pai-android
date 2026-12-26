package com.frederikberg.pai.todos.sheet

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoChange
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.kit.api.getTodoChanges
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.DaySpan
import com.frederikberg.pai.kit.todos.HistoryFailure
import com.frederikberg.pai.kit.todos.HistoryLine
import com.frederikberg.pai.kit.todos.HistoryWho
import com.frederikberg.pai.kit.todos.TodoHistory
import com.frederikberg.pai.kit.todos.TodoHistoryLines
import com.frederikberg.pai.kit.todos.TodoHistoryState
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.kit.todos.UndoRefusal
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.browse.words
import com.frederikberg.pai.todos.browse.zoneOf
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the history of one todo is drawn from. */
data class TodoHistoryUi(
    val todoId: String,
    val title: String,
    val history: TodoHistoryState,
    /** The person's principal, so their own changes read "You". */
    val me: String?,
    val today: LocalDate,
    val zone: ZoneId,
    val lists: Map<String, String> = emptyMap(),
    val tags: Map<String, String> = emptyMap(),
    val canUndo: Boolean = false,
    val encrypted: Boolean = false,
    /** A change of this todo is still on the phone, so it is not in the server's history yet. */
    val waiting: Boolean = false,
)

/** The history of the todo of [ui], read while it is open. */
@Composable
fun TodoHistoryHost(
    graph: AppGraph,
    connection: Connection,
    ui: TodoSheetUi,
    state: TodosState,
    onClose: () -> Unit,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val id = ui.todo.id
    val history =
        remember(connection, id) {
            TodoHistory(
                read = { before -> connection.api.getTodoChanges(id, before) },
                takeBack = { change -> store.undo(change, say = false) },
            )
        }
    val read by history.state.collectAsState()
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    // A change made meanwhile, here or elsewhere, gives the todo a new version.
    LaunchedEffect(history, ui.todo.version) { history.load() }
    val me = state.me
    TodoHistorySheet(
        TodoHistoryUi(
            todoId = id,
            title = ui.row.title,
            history = read,
            me = me?.principal,
            today = ui.look.today,
            zone = zoneOf(me?.prefs?.timezone),
            lists = me?.lists.orEmpty().associate { it.id to it.name },
            tags = me?.tags.orEmpty().associate { it.id to it.name },
            canUndo = ui.list?.canChange == true,
            encrypted = ui.row.encrypted,
            waiting = state.drawn.any { d -> !d.applied && d.ops.any { it["todo"] == JsonPrimitive(id) } },
        ),
        onUndo = { change ->
            scope.launch {
                if (history.undo(change)) graph.notices.show(resources.getString(R.string.todos_history_undone_now))
            }
        },
        onRetry = { scope.launch { history.load() } },
        onOlder = { scope.launch { history.loadOlder() } },
        onClose = onClose,
    )
}

/** Every change of one todo, newest first and by day: what happened in words, who did it, when, and Undo. */
@Composable
fun TodoHistorySheet(
    ui: TodoHistoryUi,
    onUndo: (changeId: String) -> Unit,
    onRetry: () -> Unit,
    onOlder: () -> Unit,
    onClose: () -> Unit,
) {
    PaiSheet(onClose, title = stringResource(R.string.todos_history), subtitle = ui.title) {
        Column(Modifier.testTag(TodosTags.HISTORY)) { HistoryContent(ui, onUndo, onRetry, onOlder) }
    }
}

@Composable
private fun HistoryContent(
    ui: TodoHistoryUi,
    onUndo: (String) -> Unit,
    onRetry: () -> Unit,
    onOlder: () -> Unit,
) {
    val history = ui.history
    if (ui.encrypted) Note(stringResource(R.string.todos_history_encrypted))
    if (ui.waiting) Note(stringResource(R.string.todos_history_waiting))
    val changes = history.changes
    val retry = NoticeAction(stringResource(R.string.todos_retry), onRetry)
    when {
        changes == null && history.failure == HistoryFailure.Offline ->
            EmptyState(
                PaiIcons.cloud,
                stringResource(R.string.todos_history_offline),
                stringResource(R.string.todos_history_offline_text),
                action = retry,
            )
        changes == null && history.failure != null ->
            EmptyState(
                PaiIcons.cloud,
                stringResource(R.string.todos_history_failed),
                stringResource(R.string.todos_history_failed_text),
                action = retry,
            )
        changes == null -> LoadingText(Modifier.padding(horizontal = 4.dp))
        changes.isEmpty() ->
            EmptyState(
                PaiIcons.history,
                stringResource(R.string.todos_history_empty),
                stringResource(R.string.todos_history_empty_text),
            )
        else -> {
            val days = remember(changes, ui.zone) { TodoHistory.days(changes, ui.zone) }
            val context = LocalContext.current
            days.forEach { (day, ofDay) ->
                day?.let { SectionLabel(DaySpan.Day(it).words(context, ui.today)) }
                PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                    ofDay.forEach { Entry(it, ui, onUndo) }
                }
            }
            if (history.failure != null) Note(stringResource(R.string.todos_history_older_failed))
            if (history.olderBefore != null) {
                val older =
                    if (history.loadingOlder) R.string.todos_history_loading_older else R.string.todos_history_older
                PaiButton(
                    stringResource(older),
                    onOlder,
                    Modifier.padding(start = 16.dp, top = 12.dp),
                    style = PaiButtonStyle.Tonal,
                    enabled = !history.loadingOlder,
                )
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    androidx.compose.material3.Text(
        text,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun Entry(
    change: TodoChange,
    ui: TodoHistoryUi,
    onUndo: (String) -> Unit,
) {
    val lines = remember(change, ui.todoId) { TodoHistoryLines.of(change, ui.todoId) }
    val words = lines.map { lineWords(it, ui) }
    val who = TodoHistoryLines.who(change, ui.me)
    val at = runCatching { OffsetDateTime.parse(change.createdAt).toInstant() }.getOrNull()
    val time = at?.let { PaiTime.clock(LocalContext.current, it, ui.zone) }
    val others = TodoHistoryLines.others(change, ui.todoId)
    val undone = change.undoneBy != null
    // Taking back the making of the todo would take the todo away, which its menu does by name.
    val canUndo = ui.canUndo && !undone && !TodoHistoryLines.creates(change, ui.todoId)
    val refusal = ui.history.refusals[change.id]
    Column(Modifier.testTag(TodosTags.change(change.id))) {
        PaiRow(
            words
                .joinToString(
                    "\n",
                ).ifEmpty { change.summary.ifBlank { stringResource(R.string.todos_history_other) } },
            leading = { PaiIcon(iconOf(who), null) },
            second = listOfNotNull(whoWords(who), time).joinToString(" · "),
            titleStyle = PaiType.body.copy(color = if (undone) PaiColors.current.on3 else PaiColors.current.on),
            titleLines = Int.MAX_VALUE,
            secondLines = Int.MAX_VALUE,
            atFirstLine = true,
            // The Undo under it brings its own room.
            padding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = if (canUndo) 4.dp else 12.dp),
        )
        val below = Modifier.padding(start = TEXT_START, end = 16.dp)
        val notes =
            listOfNotNull(
                stringResource(R.string.todos_history_reverted).takeIf { change.undoOf != null },
                stringResource(R.string.todos_history_undone).takeIf { undone },
                pluralStringResource(R.plurals.todos_history_others, others, others).takeIf { others > 0 },
            )
        notes.forEach {
            androidx.compose.material3.Text(it, style = PaiType.body2, color = PaiColors.current.on2, modifier = below)
        }
        refusal?.let {
            androidx.compose.material3.Text(
                stringResource(refusalWords(it)),
                style = PaiType.body2,
                color = PaiColors.current.red.text,
                modifier = below.padding(top = 4.dp),
            )
        }
        if (canUndo) {
            val busy = ui.history.undoing == change.id
            PaiButton(
                stringResource(
                    when {
                        busy -> R.string.todos_history_undoing
                        change.undoOf != null -> R.string.todos_history_redo
                        else -> R.string.todos_history_undo
                    },
                ),
                { onUndo(change.id) },
                Modifier.padding(start = BUTTON_START).testTag(TodosTags.undo(change.id)),
                style = PaiButtonStyle.Text,
                icon = PaiIcons.undo,
                enabled = ui.history.undoing == null,
            )
        }
        if (!canUndo && (refusal != null || notes.isNotEmpty())) Spacer(Modifier.height(12.dp))
    }
}

/** Where a row's text begins: its side padding, the icon and the gap after it. */
private val TEXT_START = 54.dp

/** A text button pads its own words, so it starts further left for them to line up. */
private val BUTTON_START = 38.dp

private fun iconOf(who: HistoryWho) =
    when (who) {
        HistoryWho.You, is HistoryWho.Person -> PaiIcons.person
        is HistoryWho.Calendar -> PaiIcons.calendarMonth
        is HistoryWho.Agent, is HistoryWho.Automation -> R.drawable.ic_smart_toy
        HistoryWho.Import, HistoryWho.Server -> PaiIcons.history
    }

@Composable
private fun whoWords(who: HistoryWho): String {
    @Composable
    fun named(
        with: Int,
        without: Int,
        name: String,
    ) = if (name.isBlank()) stringResource(without) else stringResource(with, name)
    return when (who) {
        HistoryWho.You -> stringResource(R.string.todos_history_you)
        is HistoryWho.Person -> who.name.ifBlank { stringResource(R.string.todos_history_someone) }
        is HistoryWho.Agent -> named(R.string.todos_history_agent, R.string.todos_history_an_agent, who.name)
        is HistoryWho.Calendar ->
            named(R.string.todos_history_calendar, R.string.todos_history_the_calendar, who.name)
        is HistoryWho.Automation ->
            named(R.string.todos_history_automation, R.string.todos_history_an_automation, who.name)
        HistoryWho.Import -> stringResource(R.string.todos_history_import)
        HistoryWho.Server -> stringResource(R.string.todos_history_server)
    }
}

private fun refusalWords(refusal: UndoRefusal) =
    when (refusal) {
        UndoRefusal.Changed -> R.string.todos_history_refused_changed
        UndoRefusal.Already -> R.string.todos_history_refused_already
        UndoRefusal.NotAllowed -> R.string.todos_history_refused_allowed
        UndoRefusal.Offline -> R.string.todos_history_refused_offline
        UndoRefusal.Other -> R.string.todos_history_refused_other
    }

@Composable
private fun lineWords(
    line: HistoryLine,
    ui: TodoHistoryUi,
): String =
    when (line) {
        HistoryLine.Added -> stringResource(R.string.todos_history_added)
        is HistoryLine.Title -> {
            val from = line.from
            val to = line.to
            if (from == null || to == null) {
                stringResource(R.string.todos_history_title)
            } else {
                stringResource(R.string.todos_history_renamed, from, to)
            }
        }
        is HistoryLine.Description ->
            stringResource(
                when (line.how) {
                    HistoryLine.Edit.Set -> R.string.todos_history_description_added
                    HistoryLine.Edit.Changed -> R.string.todos_history_description_changed
                    HistoryLine.Edit.Removed -> R.string.todos_history_description_removed
                },
            )
        is HistoryLine.Status ->
            stringResource(
                when (line.how) {
                    HistoryLine.Turn.Ticked -> R.string.todos_history_ticked
                    HistoryLine.Turn.TickedAgain -> R.string.todos_history_ticked_again
                    HistoryLine.Turn.Dropped -> R.string.todos_history_dropped
                    HistoryLine.Turn.Deleted -> R.string.todos_history_deleted
                    HistoryLine.Turn.Restored -> R.string.todos_history_restored
                    HistoryLine.Turn.Reopened -> R.string.todos_history_reopened
                },
            )
        is HistoryLine.Value -> valueWords(line, ui)
        is HistoryLine.Someday ->
            stringResource(
                if (line.on) R.string.todos_history_someday_on else R.string.todos_history_someday_off,
            )
        is HistoryLine.Repeat ->
            stringResource(
                when (line.how) {
                    HistoryLine.Edit.Set -> R.string.todos_history_repeat_set
                    HistoryLine.Edit.Changed -> R.string.todos_history_repeat_changed
                    HistoryLine.Edit.Removed -> R.string.todos_history_repeat_removed
                },
            )
        is HistoryLine.Moved ->
            ui.lists[line.listId]?.let { stringResource(R.string.todos_history_moved_list, it) }
                ?: stringResource(R.string.todos_history_moved_other_list)
        is HistoryLine.Parent ->
            stringResource(
                if (line.under) R.string.todos_history_under else R.string.todos_history_own,
            )
        HistoryLine.Reordered -> stringResource(R.string.todos_history_reordered)
        is HistoryLine.Encryption ->
            stringResource(
                if (line.on) R.string.todos_history_encryption_on else R.string.todos_history_encryption_off,
            )
        is HistoryLine.Tag -> {
            val name = ui.tags[line.tagId]
            when {
                name == null && line.added -> stringResource(R.string.todos_history_a_tag_added)
                name == null -> stringResource(R.string.todos_history_a_tag_removed)
                line.added -> stringResource(R.string.todos_history_tag_added, name)
                else -> stringResource(R.string.todos_history_tag_removed, name)
            }
        }
        is HistoryLine.Part -> partWords(line)
        is HistoryLine.Desk ->
            stringResource(
                if (line.on) R.string.todos_history_desk_on else R.string.todos_history_desk_off,
            )
    }

@Composable
private fun partWords(line: HistoryLine.Part): String {
    val what =
        stringResource(
            when (line.what) {
                HistoryLine.Kind.File -> R.string.todos_history_file
                HistoryLine.Kind.Link -> R.string.todos_history_link
                HistoryLine.Kind.Reminder -> R.string.todos_history_reminder
            },
        )
    val how =
        stringResource(
            when (line.how) {
                HistoryLine.Edit.Set -> R.string.todos_history_part_added
                HistoryLine.Edit.Changed -> R.string.todos_history_part_changed
                HistoryLine.Edit.Removed -> R.string.todos_history_part_removed
            },
            what,
        )
    return line.name?.let { stringResource(R.string.todos_history_part_named, how, it) } ?: how
}

/** "Date moved from Mon 28 Dec to Wed 30 Dec", and the same for the other fields that have a value or none. */
@Composable
private fun valueWords(
    line: HistoryLine.Value,
    ui: TodoHistoryUi,
): String {
    if (line.field == HistoryLine.Field.Lead) return stringResource(R.string.todos_history_lead)
    val field =
        stringResource(
            when (line.field) {
                HistoryLine.Field.Day -> R.string.todos_history_day
                HistoryLine.Field.Time -> R.string.todos_history_time
                HistoryLine.Field.Length -> R.string.todos_history_length
                HistoryLine.Field.Deadline -> R.string.todos_history_deadline
                else -> R.string.todos_history_horizon
            },
        )
    val from = line.from?.let { valueOf(line.field, it, ui.today) }
    val to = line.to?.let { valueOf(line.field, it, ui.today) }
    return when {
        from != null && to != null -> stringResource(R.string.todos_history_moved, field, from, to)
        to != null -> stringResource(R.string.todos_history_set, field, to)
        else -> stringResource(R.string.todos_history_removed, field)
    }
}

@Composable
private fun valueOf(
    field: HistoryLine.Field,
    stored: String,
    today: LocalDate,
): String {
    val context = LocalContext.current
    return when (field) {
        HistoryLine.Field.Day, HistoryLine.Field.Deadline -> {
            val date = runCatching { LocalDate.parse(stored) }.getOrNull() ?: return stored
            val skeleton = if (date.year == today.year) "EEEdMMM" else "EEEdMMMy"
            val locale = LocalConfiguration.current.locales[0]
            DateTimeFormatter
                .ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
                .format(date)
        }
        HistoryLine.Field.Time -> TodoWords.time(context, stored)
        HistoryLine.Field.Length -> stored.toIntOrNull()?.let { TodoWords.length(context, it) } ?: stored
        else -> HORIZONS[stored]?.let { TodoWords.horizon(context, it) } ?: stored
    }
}

/** The numbers the server stores a horizon as. */
private val HORIZONS =
    mapOf("1" to TodoHorizon.Now, "2" to TodoHorizon.Week, "3" to TodoHorizon.Soon, "4" to TodoHorizon.Whenever)
