package com.frederikberg.pai.todos.sheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoAttachment
import com.frederikberg.pai.contract.TodoLink
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoNudge
import com.frederikberg.pai.contract.TodoStatus
import com.frederikberg.pai.kit.markdown.MarkdownParser
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoUpload
import com.frederikberg.pai.kit.todos.repeatOf
import com.frederikberg.pai.todos.Tick
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenuScope
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSheetControl
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.markdown.MarkdownBlocks
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

/** Everything the page of one todo shows. */
data class TodoSheetUi(
    val row: TodoRow,
    val look: TodoRowLook,
    /** The description as this phone reads it; null while only its first line is known. */
    val body: String? = "",
    val list: TodoList? = null,
    val nudges: List<TodoNudge> = emptyList(),
    val children: List<TodoRow> = emptyList(),
    val files: List<TodoAttachment> = emptyList(),
    val uploads: List<TodoUpload> = emptyList(),
    val links: List<TodoLink> = emptyList(),
    /** A description of the person's the server did not take. */
    val unsaved: String? = null,
    /** It was refused because the description was changed elsewhere. */
    val conflict: Boolean = false,
    val keyOnPhone: Boolean = false,
) {
    val todo: Todo get() = row.todo

    /** Title, description, files and subtasks may be changed. */
    val canWrite: Boolean get() = list?.canWrite == true && todo.status != TodoStatus.Deleted

    /** Everything else may be, too. */
    val canChange: Boolean get() = list?.canChange == true && todo.status != TodoStatus.Deleted

    /** It is in the person's own personal list, the only place an encrypted todo lives. */
    val encryptable: Boolean get() = list?.kind == "personal" && canChange
}

/** The things of a todo that are chosen on a sheet of their own. */
enum class Choice {
    When,
    Reminders,
    Reminder,
    Tags,
    Deadline,
    Horizon,
    Repeat,
    Length,
    List,
    Parent,
    Session,
    DoneOn,
    History,
}

/** What the menu of a todo does at once. */
enum class TodoAct { Desk, MoveOut, Encrypt, Decrypt, Duplicate, Share, Skip, Drop, Delete, Restore, Reopen }

class TodoSheetActions(
    val onDismiss: () -> Unit = {},
    /** A press on a ring; true when the sheet of the ticked todo should go. */
    val onTick: (TodoRow) -> Boolean = { false },
    val onRename: (String) -> Unit = {},
    val onChoose: (Choice) -> Unit = {},
    val onAct: (TodoAct) -> Unit = {},
    val onDescription: () -> Unit = {},
    val onKeepMine: () -> Unit = {},
    val onTakeTheirs: () -> Unit = {},
    val onOpen: (ref: String) -> Unit = {},
    val onOpenEncryption: () -> Unit = {},
    val onLink: (String) -> Unit = {},
    val files: FileActions = FileActions(),
    val onOpenLink: (TodoLink) -> Unit = {},
    val onRemoveLink: (TodoLink) -> Unit = {},
)

/**
 * One todo over its page: its ring and title, the description, its fields as rows that say what they are, its subtasks
 * and files. Every change saves at once and is said with an Undo; the sheet has no button to close or to save.
 *
 * [ui] is null while nothing is known of the todo yet; [failed]: it could not be read. [addSubtask] is the line that
 * adds one, null when none may be added.
 */
@Composable
fun TodoSheet(
    ui: TodoSheetUi?,
    failed: Boolean,
    acts: TodoSheetActions,
    addSubtask: (@Composable () -> Unit)?,
) {
    PaiSheet(acts.onDismiss, Modifier.fillMaxHeight(TALL)) { sheet ->
        Column(Modifier.fillMaxWidth().testTag(TodosTags.SHEET)) {
            if (ui == null) {
                if (failed) {
                    Text(
                        stringResource(R.string.todos_sheet_failed),
                        style = PaiType.body,
                        color = PaiColors.current.on2,
                        modifier = Modifier.padding(20.dp),
                    )
                } else {
                    LoadingText(Modifier.padding(horizontal = 20.dp))
                }
                return@Column
            }
            val focus = LocalFocusManager.current
            StatusCard(ui, acts, sheet)
            Head(ui, acts, sheet)
            Description(ui, acts, focus)
            FieldRows(ui, acts.files) {
                focus.clearFocus()
                acts.onChoose(it)
            }
            Subtasks(ui, acts, addSubtask)
            Files(ui, acts.files)
            Links(ui, { link -> sheet.close { acts.onOpenLink(link) } }, acts.onRemoveLink)
        }
    }
}

/** The share of the window the sheet stands at, so it does not grow and shrink with what it holds. */
private const val TALL = 0.9f

/** Says that the todo is not open, and brings it back. */
@Composable
private fun StatusCard(
    ui: TodoSheetUi,
    acts: TodoSheetActions,
    sheet: PaiSheetControl,
) {
    val modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
    when (ui.todo.status) {
        TodoStatus.Deleted ->
            NoticeCard(
                stringResource(R.string.todos_one_deleted_here),
                modifier,
                hue = PaiHue.Red,
                icon = PaiIcons.delete,
                action =
                    NoticeAction(stringResource(R.string.todos_one_restore)) { acts.onAct(TodoAct.Restore) }
                        .takeIf { ui.list?.canChange == true },
            )
        TodoStatus.Dropped ->
            NoticeCard(
                stringResource(R.string.todos_one_dropped),
                modifier,
                hue = PaiHue.Grey,
                icon = PaiIcons.block,
                action =
                    NoticeAction(stringResource(R.string.todos_one_reopen)) { acts.onAct(TodoAct.Reopen) }
                        .takeIf { ui.canChange },
            )
        else -> {
            val parent = ui.row.parentTitle ?: return
            val ref =
                ui.todo.parent
                    ?.number
                    ?.toString() ?: ui.todo.parentId ?: return
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .padding(start = 8.dp)
                        .clickable(role = Role.Button) { sheet.close { acts.onOpen(ref) } }
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp),
            ) {
                Text(
                    stringResource(R.string.todos_one_part_of, parent),
                    style = PaiType.body2,
                    color = PaiColors.current.accentText,
                    maxLines = 2,
                    modifier = Modifier.weight(1f, fill = false),
                )
                PaiIcon(PaiIcons.chevronRight, null, tint = PaiColors.current.accentText, size = 20.dp)
            }
        }
    }
}

@Composable
private fun Head(
    ui: TodoSheetUi,
    acts: TodoSheetActions,
    sheet: PaiSheetControl,
) {
    Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.Top) {
        Row(Modifier.padding(top = 13.dp)) {
            Tick(ui.row, ui.canChange, { if (acts.onTick(ui.row)) sheet.close() }, size = 28.dp)
        }
        Title(ui, acts.onRename, Modifier.weight(1f).padding(start = 14.dp, top = 12.dp, bottom = 6.dp))
        MoreButton(Modifier.testTag(TodosTags.SHEET_MORE)) { TodoMenu(ui, acts, sheet) }
    }
}

/** The title, changed where it stands: leaving it or Return saves, an emptied one goes back to what it was. */
@Composable
private fun Title(
    ui: TodoSheetUi,
    onRename: (String) -> Unit,
    modifier: Modifier,
) {
    val colors = PaiColors.current
    val done = ui.row.done
    val style =
        PaiType.headline.written.copy(
            fontSize = PaiType.title.fontSize * TITLE_GROWS,
            color = if (done) colors.on3 else colors.on,
            textDecoration = if (done) TextDecoration.LineThrough else null,
        )
    val lock = ui.row.encrypted
    Row(modifier, verticalAlignment = Alignment.Top) {
        if (lock) {
            PaiIcon(
                PaiIcons.lock,
                stringResource(R.string.e2e_encrypted),
                Modifier.padding(top = 6.dp, end = 6.dp),
                tint = colors.on3,
                size = 18.dp,
            )
        }
        if (!ui.canWrite || ui.row.locked) {
            Text(ui.row.title, style = style, modifier = Modifier.semantics { heading() }.testTag(TodosTags.TITLE))
            return@Row
        }
        val state = rememberTextFieldState(ui.row.title)
        val interactions = remember { MutableInteractionSource() }
        val focused by interactions.collectIsFocusedAsState()
        val focus = LocalFocusManager.current
        val name = stringResource(R.string.todos_one_title)
        TitleSaver(state, ui.row.title, focused, onRename)
        BasicTextField(
            state,
            Modifier
                .fillMaxWidth()
                .testTag(TodosTags.TITLE)
                .semantics { contentDescription = name }
                .onPreviewKeyEvent {
                    val enter = it.key == Key.Enter || it.key == Key.NumPadEnter
                    if (enter && it.type == KeyEventType.KeyDown) focus.clearFocus()
                    enter
                },
            inputTransformation = OneParagraph,
            textStyle = style,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            onKeyboardAction = { focus.clearFocus() },
            interactionSource = interactions,
            cursorBrush = SolidColor(colors.accentText),
        )
    }
}

/** 22 sp of the 20 sp title style. */
private const val TITLE_GROWS = 1.1f

/** A title wraps but has no line breaks: a pasted one becomes a space. */
private val OneParagraph =
    InputTransformation {
        for (at in length - 1 downTo 0) if (asCharSequence()[at] == '\n') replace(at, at + 1, " ")
    }

@Composable
private fun TitleSaver(
    state: TextFieldState,
    stored: String,
    focused: Boolean,
    onRename: (String) -> Unit,
) {
    val title by rememberUpdatedState(stored)
    val rename by rememberUpdatedState(onRename)
    var typing by remember { mutableStateOf(false) }

    fun save() {
        val text = state.text.toString().trim()
        if (text.isNotEmpty() && text != title) rename(text)
    }
    LaunchedEffect(focused, stored) {
        if (focused) {
            typing = true
        } else {
            if (typing) save()
            // Emptied, or changed elsewhere meanwhile; a title just saved comes back as the stored one.
            val left = state.text.toString().trim()
            if (!typing || left.isEmpty()) state.setTextAndPlaceCursorAtEnd(title)
            typing = false
        }
    }
    DisposableEffect(Unit) { onDispose { if (typing) save() } }
}

/** The entries of a todo's menu, in the order of how often they are wanted; what takes it away stands last. */
@Composable
private fun PaiMenuScope.TodoMenu(
    ui: TodoSheetUi,
    acts: TodoSheetActions,
    sheet: PaiSheetControl,
) {
    val todo = ui.todo
    val open = todo.status.isOpen
    val may = ui.canChange

    @Composable
    fun act(
        text: Int,
        icon: Int,
        act: TodoAct,
        danger: Boolean = false,
    ) = Item(stringResource(text), icon, Modifier.testTag(TodosTags.action(act.name)), danger) {
        if (act == TodoAct.Delete) sheet.close { acts.onAct(act) } else acts.onAct(act)
    }

    @Composable
    fun choose(
        text: Int,
        icon: Int,
        choice: Choice,
    ) = Item(stringResource(text), icon, Modifier.testTag(TodosTags.action(choice.name))) { acts.onChoose(choice) }
    if (open) {
        act(
            if (todo.onDesk) R.string.todos_one_desk_off else R.string.todos_one_desk_on,
            if (todo.onDesk) PaiIcons.keepFill else PaiIcons.keep,
            TodoAct.Desk,
        )
    }
    if (may && open) {
        if (repeatOf(todo) != null) act(R.string.todos_one_skip, PaiIcons.skipNext, TodoAct.Skip)
        choose(R.string.todos_one_done_earlier, R.drawable.ic_event_available, Choice.DoneOn)
        if (todo.parentId == null) choose(R.string.todos_one_move_list, PaiIcons.moveItem, Choice.List)
    }
    if (may) act(R.string.todos_one_duplicate, PaiIcons.contentCopy, TodoAct.Duplicate)
    if (todo.number != null) act(R.string.todos_one_share, PaiIcons.iosShare, TodoAct.Share)
    Divider()
    if (may && open) {
        choose(R.string.todos_one_move_under, PaiIcons.subdirectoryArrowRight, Choice.Parent)
        if (todo.parentId != null) act(R.string.todos_one_move_out, Sign.Todos.icon, TodoAct.MoveOut)
    }
    if (may) {
        choose(R.string.todos_one_link_session, Sign.Session.icon, Choice.Session)
        if (ui.encryptable && !ui.row.locked) {
            if (ui.row.encrypted) {
                act(R.string.todos_one_decrypt, PaiIcons.lockOpen, TodoAct.Decrypt)
            } else {
                act(R.string.e2e_encrypt, PaiIcons.lock, TodoAct.Encrypt)
            }
        }
    }
    choose(R.string.todos_history, PaiIcons.history, Choice.History)
    if (may) {
        Divider()
        if (open) act(R.string.todos_one_drop, PaiIcons.block, TodoAct.Drop)
        act(R.string.todos_one_delete, PaiIcons.delete, TodoAct.Delete, danger = true)
    }
}

/** The description as it reads; a press anywhere on it opens the editor, a press on a link the link. */
@Composable
private fun Description(
    ui: TodoSheetUi,
    acts: TodoSheetActions,
    focus: FocusManager,
) {
    val colors = PaiColors.current
    if (ui.row.locked) {
        Column(Modifier.padding(start = 62.dp, end = 20.dp, bottom = 8.dp)) {
            Text(stringResource(R.string.todos_one_locked), style = PaiType.body, color = colors.on2)
            PaiButton(
                stringResource(R.string.e2e_open_settings),
                acts.onOpenEncryption,
                Modifier.padding(top = 8.dp),
                style = PaiButtonStyle.Tonal,
            )
        }
        return
    }
    ui.unsaved?.let { mine -> UnsavedCard(mine, ui.conflict, acts) }
    val text = ui.body ?: ui.todo.bodyPreview
    if (text.isBlank() && !ui.canWrite) return
    val edit = stringResource(R.string.todos_one_description_edit)
    val open = {
        focus.clearFocus()
        acts.onDescription()
    }
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (ui.canWrite) {
                    Modifier.clickable(onClickLabel = edit, role = Role.Button, onClick = open)
                } else {
                    Modifier
                },
            ).heightIn(min = 48.dp)
            .padding(start = 62.dp, end = 20.dp, top = 4.dp, bottom = 14.dp)
            .testTag(TodosTags.DESCRIPTION),
    ) {
        if (text.isBlank()) {
            Text(
                stringResource(R.string.todos_one_description_add),
                style = PaiType.body,
                color = colors.on3,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            return@Column
        }
        val blocks = remember(text) { MarkdownParser.parse(text) }
        MarkdownBlocks(
            blocks.take(BLOCKS),
            color = colors.on2,
            onLink = acts.onLink,
        )
        if (blocks.size > BLOCKS) {
            Text(
                stringResource(R.string.todos_one_description_more),
                style = PaiType.label,
                color = colors.accentText,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** A longer description is read on its own screen, so the todo's fields stay near. */
private const val BLOCKS = 12

/** The person's description that did not go through, whole, until they decide which one counts. */
@Composable
private fun UnsavedCard(
    mine: String,
    conflict: Boolean,
    acts: TodoSheetActions,
) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) {
        NoticeCard(
            stringResource(
                if (conflict) R.string.todos_one_changed_elsewhere_text else R.string.todos_one_not_saved_text,
            ) + "\n\n" + mine,
            title =
                stringResource(
                    if (conflict) R.string.todos_one_changed_elsewhere else R.string.todos_one_not_saved,
                ),
            icon = Sign.Warning.icon,
        )
        Row(Modifier.padding(top = 4.dp)) {
            PaiButton(
                stringResource(R.string.todos_one_keep_mine),
                acts.onKeepMine,
                Modifier.testTag(TodosTags.KEEP_MINE),
                style = PaiButtonStyle.Tonal,
            )
            PaiButton(
                stringResource(R.string.todos_one_take_theirs),
                acts.onTakeTheirs,
                style = PaiButtonStyle.Text,
            )
        }
    }
}
