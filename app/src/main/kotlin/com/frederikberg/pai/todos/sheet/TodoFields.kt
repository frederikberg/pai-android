package com.frederikberg.pai.todos.sheet

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoAttachment
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoLink
import com.frederikberg.pai.contract.TodoNudge
import com.frederikberg.pai.contract.TodoWhen
import com.frederikberg.pai.kit.todos.TodoDates
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.kit.todos.TodoReminders
import com.frederikberg.pai.kit.todos.repeatOf
import com.frederikberg.pai.todos.TodoRowItem
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.colors
import com.frederikberg.pai.todos.ink
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.todos.ring
import com.frederikberg.pai.todos.todoIcon
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenuScope
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PressMenu
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.Tag
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHueColors
import com.frederikberg.pai.ui.theme.PaiType
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** One field as its row draws it. */
private class Field(
    val name: String,
    val label: String,
    val icon: Int,
    /** Null: nothing is set. */
    val value: String?,
    val choice: Choice,
    val none: String,
    val ink: Color? = null,
    val iconInk: Color? = null,
    val tags: List<Pair<String, PaiHueColors>> = emptyList(),
)

/**
 * The fields of a todo as rows with their names: the day, the reminder and the tags always, any other once it holds
 * something, the rest behind "More".
 */
@Composable
internal fun FieldRows(
    ui: TodoSheetUi,
    files: FileActions,
    onChoose: (Choice) -> Unit,
) {
    var more by rememberSaveable { mutableStateOf(false) }
    val always = listOf(day(ui), reminder(ui), tags(ui))
    val others = others(ui)
    // A reminder is the person's own, whatever the list allows them.
    val shown = always.filter { ui.canChange || it.value != null || it.choice == Choice.Reminders }
    PaiGroup(Modifier.padding(horizontal = 16.dp)) {
        // Every todo is in a list, so that one says nothing until it is asked for.
        val (rest, set) = others.partition { it.value == null || it.choice == Choice.List }
        (shown + set).forEach { FieldRow(it, ui, onChoose) }
        if (ui.canChange) {
            val noFiles = ui.files.isEmpty() && ui.uploads.isEmpty()
            if (rest.isNotEmpty() || noFiles) {
                PaiRow(
                    if (more) stringResource(R.string.todos_one_less) else moreWords(rest, noFiles),
                    Modifier.testTag(TodosTags.field("more")),
                    leading = { PaiIcon(PaiIcons.addCircle, null) },
                    titleStyle = PaiType.row.copy(color = PaiColors.current.on2),
                    opens = RowOpens.Here(more),
                    onClick = { more = !more },
                )
                if (more) {
                    rest.forEach { FieldRow(it, ui, onChoose) }
                    if (noFiles) {
                        PressMenu({ AddFileMenu(files) }) { open ->
                            PaiRow(
                                stringResource(R.string.todos_one_files),
                                Modifier.testTag(TodosTags.field("files")),
                                leading = { PaiIcon(PaiIcons.attachFile, null) },
                                titleStyle = PaiType.meta.copy(color = PaiColors.current.on2),
                                second = stringResource(R.string.todos_one_add_file),
                                secondStyle = PaiType.row.copy(color = PaiColors.current.on3),
                                onClick = open,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** "More: repeat, list, files": what is behind the row. */
@Composable
private fun moreWords(
    rest: List<Field>,
    noFiles: Boolean,
): String {
    val names = rest.map { it.label } + if (noFiles) listOf(stringResource(R.string.todos_one_files)) else emptyList()
    return stringResource(R.string.todos_one_more, names.joinToString(", ") { it.lowercase(Locale.getDefault()) })
}

@Composable
private fun FieldRow(
    field: Field,
    ui: TodoSheetUi,
    onChoose: (Choice) -> Unit,
) {
    val colors = PaiColors.current
    val may = ui.canChange || field.choice == Choice.Reminders
    PaiRow(
        field.label,
        Modifier.testTag(TodosTags.field(field.name)),
        leading = { PaiIcon(field.icon, null, tint = field.iconInk ?: field.ink ?: colors.on2) },
        titleStyle = PaiType.meta.copy(color = colors.on2),
        titleLines = 1,
        second = (field.value ?: field.none).takeIf { field.tags.isEmpty() },
        secondStyle = PaiType.row.copy(color = if (field.value == null) colors.on3 else field.ink ?: colors.on),
        secondLines = 3,
        marks = if (field.tags.isEmpty()) null else ({ field.tags.forEach { (name, hue) -> Tag(name, hue) } }),
        opens = if (may) RowOpens.Place else RowOpens.Nothing,
        onClick = if (may) ({ onChoose(field.choice) }) else null,
    )
}

@Composable
private fun inkOf(
    date: String,
    time: String?,
    look: TodoRowLook,
): Color? {
    val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
    val clock = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    val tone = TodoDates.tone(day, look.today, clock, look.clock)
    return if (tone == com.frederikberg.pai.kit.todos.DayTone.Later) null else tone.ink
}

@Composable
private fun day(ui: TodoSheetUi): Field {
    val day = ui.todo.whenDay
    return Field(
        "when",
        stringResource(R.string.todos_when),
        PaiIcons.event,
        day?.let { TodoWords.planned(LocalContext.current, it, ui.look.today) }
            ?: stringResource(R.string.todos_someday).takeIf { ui.todo.someday },
        Choice.When,
        stringResource(R.string.todos_no_date),
        ink = day?.takeIf { ui.todo.status.isOpen }?.let { inkOf(it.date, it.time, ui.look) },
    )
}

@Composable
private fun reminder(ui: TodoSheetUi): Field =
    Field(
        "reminder",
        stringResource(R.string.todos_reminder),
        Sign.Reminder.icon,
        when (ui.nudges.size) {
            0 -> null
            1 -> momentOf(ui.nudges[0], ui.todo, ui.look.today)
            else -> pluralStringResource(R.plurals.todos_one_reminders, ui.nudges.size, ui.nudges.size)
        },
        Choice.Reminders,
        stringResource(R.string.todos_none),
    )

/** When a reminder rings: "Today 16:00"; what it was set as while the todo lacks the day it counts from. */
@Composable
internal fun momentOf(
    nudge: TodoNudge,
    todo: Todo,
    today: LocalDate,
): String {
    val context = LocalContext.current
    val meaning = TodoReminders.meaning(nudge)
    val at = TodoReminders.moment(meaning, todo) ?: return TodoWords.reminder(context, meaning)
    val time = "%02d:%02d".format(at.hour, at.minute)
    return TodoWords.planned(context, TodoWhen(at.toLocalDate().toString(), time), today).orEmpty()
}

@Composable
private fun tags(ui: TodoSheetUi): Field {
    val tags = ui.todo.tags
    return Field(
        "tags",
        stringResource(R.string.todos_tags),
        PaiIcons.sell,
        tags.joinToString().ifEmpty { null },
        Choice.Tags,
        stringResource(R.string.todos_none),
        tags =
            tags.map {
                TodoLook.leaf(it) to
                    ui.look.tags
                        .of(it)
                        .colors
            },
    )
}

@Composable
private fun others(ui: TodoSheetUi): List<Field> {
    val context = LocalContext.current
    val todo = ui.todo
    val due = todo.deadline
    val dueDay = due?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() }
    val fields =
        mutableListOf(
            Field(
                "deadline",
                stringResource(R.string.todos_one_deadline),
                PaiIcons.flag,
                dueDay?.let { TodoWords.day(context, it, ui.look.today) },
                Choice.Deadline,
                stringResource(R.string.todos_none),
                ink = due?.takeIf { todo.status.isOpen }?.let { inkOf(it.date, null, ui.look) },
            ),
            Field(
                "repeat",
                stringResource(R.string.todos_one_repeat),
                PaiIcons.repeat,
                repeatOf(todo)?.let { TodoWords.repeat(context, it) },
                Choice.Repeat,
                stringResource(R.string.todos_one_never),
            ),
            Field(
                "horizon",
                stringResource(R.string.todos_one_horizon),
                PaiIcons.radioButtonUnchecked,
                TodoWords.horizon(context, todo.horizon).takeIf { todo.horizon != TodoHorizon.Whenever },
                Choice.Horizon,
                stringResource(R.string.todos_horizon_whenever),
                iconInk = todo.horizon.ring,
            ),
        )
    todo.whenDay?.takeIf { it.time != null }?.let { day ->
        fields +=
            Field(
                "length",
                stringResource(R.string.todos_one_length),
                PaiIcons.timer,
                day.minutes?.let { TodoWords.length(context, it) },
                Choice.Length,
                stringResource(R.string.todos_none),
            )
    }
    // A subtask lives in its parent's list.
    ui.list?.takeIf { todo.parentId == null }?.let { list ->
        val look = TodoLook.of(list)
        fields +=
            Field(
                "list",
                stringResource(R.string.todos_list),
                todoIcon(look.icon),
                list.name,
                Choice.List,
                list.name,
                iconInk = look.color.onPage,
            )
    }
    return fields
}

/** The subtasks, done ones struck in their place, and the line that adds the next one. */
@Composable
internal fun Subtasks(
    ui: TodoSheetUi,
    acts: TodoSheetActions,
    add: (@Composable () -> Unit)?,
) {
    if (ui.children.isEmpty() && add == null) return
    val done = ui.children.count { it.done }
    SectionLabel(
        stringResource(R.string.todos_subtasks),
        trailing = {
            if (ui.children.isNotEmpty()) {
                Text(
                    stringResource(R.string.todos_done_of, done, ui.children.size),
                    style = PaiType.label,
                    color = PaiColors.current.on3,
                )
            }
        },
    )
    ui.children.forEachIndexed { index, child ->
        TodoRowItem(
            child,
            ui.look,
            canTick = ui.canChange,
            onTick = { acts.onTick(child) },
            onOpen = { if (!child.pending) acts.onOpen(child.todo.number?.toString() ?: child.todo.id) },
            modifier = Modifier.hairlineAbove(index > 0).padding(horizontal = 4.dp),
            showParent = false,
        )
    }
    if (add != null) {
        Column(Modifier.hairlineAbove(ui.children.isNotEmpty())) { add() }
    }
}

/** "Add subtask", which becomes a field where it stands; Return adds and keeps it for the next one. */
@Composable
internal fun SubtaskLine(
    state: TextFieldState,
    open: Boolean,
    onOpen: () -> Unit,
    onAdd: () -> Unit,
    /** How many there are: the line moves down with each and stays above the keyboard. */
    count: Int,
    below: @Composable () -> Unit = {},
) {
    if (!open) {
        PaiRow(
            stringResource(R.string.todos_one_add_subtask),
            Modifier.padding(horizontal = 4.dp).testTag(TodosTags.ADD_SUBTASK),
            leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
            titleStyle = PaiType.row.copy(color = PaiColors.current.accentText),
            onClick = onOpen,
        )
        return
    }
    val shown = remember { BringIntoViewRequester() }
    LaunchedEffect(count) {
        withFrameNanos { }
        shown.bringIntoView()
    }
    PaiField(
        state,
        stringResource(R.string.todos_one_subtask_hint),
        Modifier
            .bringIntoViewRequester(shown)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .focusWhenShown()
            .testTag(TodosTags.SUBTASK_FIELD),
        leadingIcon = PaiIcons.add,
        trailing = {
            if (state.text.isNotBlank()) {
                PaiIconButton(
                    PaiIcons.arrowUpward,
                    stringResource(R.string.todos_add),
                    onAdd,
                    Modifier.testTag(TodosTags.ADD_SEND),
                    tint = PaiColors.current.accentText,
                )
            }
        },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        onKeyboardAction = { onAdd() },
    )
    below()
}

data class FileActions(
    val onOpen: (TodoAttachment) -> Unit = {},
    val onRemove: (TodoAttachment) -> Unit = {},
    val onRetry: (id: String) -> Unit = {},
    val onForget: (id: String) -> Unit = {},
    val onPhoto: () -> Unit = {},
    val onCamera: () -> Unit = {},
    val onFile: () -> Unit = {},
)

/** The files with their sizes, those still on their way too. */
@Composable
internal fun Files(
    ui: TodoSheetUi,
    acts: FileActions,
) {
    // Without any, the first one is added from the fields; who may not change those adds it here.
    if (ui.files.isEmpty() && ui.uploads.isEmpty() && (ui.canChange || !ui.canWrite)) return
    val context = LocalContext.current
    SectionLabel(stringResource(R.string.todos_one_files))
    ui.files.forEachIndexed { index, file ->
        PaiRow(
            file.name,
            Modifier.hairlineAbove(index > 0).padding(horizontal = 4.dp),
            leading = { PaiIcon(iconOf(file.contentType), null) },
            second = Formatter.formatShortFileSize(context, file.size),
            trailing = {
                if (ui.canWrite) {
                    MoreButton {
                        Item(stringResource(R.string.todos_one_remove_file), PaiIcons.delete, danger = true) {
                            acts.onRemove(file)
                        }
                    }
                }
            },
            onClick = { acts.onOpen(file) },
        )
    }
    ui.uploads.forEach { file ->
        PaiRow(
            file.name,
            Modifier.hairlineAbove().padding(horizontal = 4.dp),
            leading = { PaiIcon(iconOf(file.contentType), null) },
            second = stringResource(if (file.failed) R.string.todos_one_not_sent else R.string.todos_one_sending),
            secondStyle =
                if (file.failed) PaiType.body2.copy(color = PaiColors.current.red.text) else PaiType.body2,
            trailing = {
                if (file.failed) {
                    PaiIconButton(
                        PaiIcons.close,
                        stringResource(R.string.kit_remove, file.name),
                        { acts.onForget(file.id) },
                    )
                }
            },
            onClick = if (file.failed) ({ acts.onRetry(file.id) }) else null,
        )
    }
    if (ui.canWrite) {
        PressMenu({ AddFileMenu(acts) }) { open ->
            PaiRow(
                stringResource(R.string.todos_one_add_file),
                Modifier.hairlineAbove(ui.files.isNotEmpty() || ui.uploads.isNotEmpty()).padding(horizontal = 4.dp),
                leading = { PaiIcon(PaiIcons.attachFile, null, tint = PaiColors.current.accentText) },
                titleStyle = PaiType.row.copy(color = PaiColors.current.accentText),
                onClick = open,
            )
        }
    }
}

@Composable
private fun PaiMenuScope.AddFileMenu(acts: FileActions) {
    Item(stringResource(R.string.todos_one_photo), PaiIcons.photoLibrary, onClick = acts.onPhoto)
    Item(stringResource(R.string.todos_one_camera), PaiIcons.photoCamera, onClick = acts.onCamera)
    Item(stringResource(R.string.todos_one_file), Sign.AddFile.icon, onClick = acts.onFile)
}

private fun iconOf(contentType: String): Int =
    when {
        contentType.startsWith("image/") -> PaiIcons.image
        contentType == "application/pdf" -> PaiIcons.pictureAsPdf
        else -> PaiIcons.draft
    }

/** What the todo points at. */
@Composable
internal fun Links(
    ui: TodoSheetUi,
    onOpen: (TodoLink) -> Unit,
    onRemove: (TodoLink) -> Unit,
) {
    if (ui.links.isEmpty()) return
    SectionLabel(stringResource(R.string.todos_one_links))
    ui.links.forEachIndexed { index, link ->
        val session = link.kind == "session"
        PaiRow(
            link.label ?: if (session) stringResource(R.string.todos_one_session) else link.target,
            Modifier.hairlineAbove(index > 0).padding(horizontal = 4.dp),
            leading = { PaiIcon(if (session) Sign.Session.icon else PaiIcons.link, null) },
            trailing = {
                if (ui.canChange) {
                    MoreButton {
                        Item(stringResource(R.string.todos_one_remove_link), PaiIcons.delete, danger = true) {
                            onRemove(link)
                        }
                    }
                }
            },
            opens = RowOpens.Place,
            onClick = { onOpen(link) },
        )
    }
}
