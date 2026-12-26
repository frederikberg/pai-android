package com.frederikberg.pai.todos.add

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.PickedFiles
import com.frederikberg.pai.contract.TodoHorizon
import com.frederikberg.pai.contract.TodoParseToken
import com.frederikberg.pai.dictation.RecordingBar
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.AddField
import com.frederikberg.pai.kit.todos.AddPicks
import com.frederikberg.pai.kit.todos.AddPlace
import com.frederikberg.pai.kit.todos.Added
import com.frederikberg.pai.kit.todos.DayTone
import com.frederikberg.pai.kit.todos.NewFile
import com.frederikberg.pai.kit.todos.NewTodo
import com.frederikberg.pai.kit.todos.TodoDates
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.kit.todos.TodoReminders
import com.frederikberg.pai.kit.todos.add
import com.frederikberg.pai.kit.todos.addDescribed
import com.frederikberg.pai.kit.todos.addLines
import com.frederikberg.pai.kit.todos.carriedTokens
import com.frederikberg.pai.kit.todos.reminderAt
import com.frederikberg.pai.kit.todos.reminderBefore
import com.frederikberg.pai.kit.todos.repeatOf
import com.frederikberg.pai.todos.TodoActions
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.colors
import com.frederikberg.pai.todos.pick.DayChoice
import com.frederikberg.pai.todos.pick.DeadlineSheet
import com.frederikberg.pai.todos.pick.ListSheet
import com.frederikberg.pai.todos.pick.ReminderChoice
import com.frederikberg.pai.todos.pick.ReminderSheet
import com.frederikberg.pai.todos.pick.RepeatSheet
import com.frederikberg.pai.todos.pick.TagSheet
import com.frederikberg.pai.todos.pick.WhenSheet
import com.frederikberg.pai.todos.sheet.momentOf
import com.frederikberg.pai.todos.todoIcon
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiCircleButton
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiHueColors
import com.frederikberg.pai.ui.theme.PaiTokens
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

/** What stands over the add sheet while something is chosen for the new todo. */
private enum class Picker { When, Reminder, Tags, List, Deadline, Repeat }

/**
 * Adding todos, one after the other: the line on the keyboard, what will be saved as chips under it, and the sheet
 * stays for the next. Opened in full it has the description too. What the line holds is kept on this phone while it is
 * not empty, so leaving by accident loses nothing.
 */
@Composable
fun AddTodoSheet(
    graph: AppGraph,
    connection: Connection,
    place: AddPlace,
    actions: TodoActions,
    onClose: () -> Unit,
) {
    val store = remember(graph, connection) { graph.todosStore(connection) }
    val state by store.state.collectAsState()
    val context = LocalContext.current
    val prefs = remember(graph) { graph.prefs("todos") }
    val me = state.me
    val look = TodoRowLook.of(me)
    val lists = me?.lists.orEmpty().filter { it.canWrite && !it.archived }

    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val kept = prefs.getString(KEPT_LINE, "").orEmpty()
        mutableStateOf(TextFieldValue(kept, TextRange(kept.length)))
    }
    var body by rememberSaveable { mutableStateOf(prefs.getString(KEPT_BODY, "").orEmpty()) }
    // The buttons' choices, the files and the reading of one line; a fresh one after each add.
    var draft by remember { mutableStateOf(NewTodo("", place = place)) }
    var full by rememberSaveable { mutableStateOf(body.isNotEmpty()) }
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    var recording by rememberSaveable { mutableStateOf(false) }
    var described by rememberSaveable { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf<Int?>(null) }
    var added by remember { mutableStateOf<Added?>(null) }
    var encrypted by remember { mutableStateOf(prefs.getBoolean(ENCRYPT_NEW, false)) }

    val listId = draft.preview(look.today.toString(), me?.prefs?.defaultListId).listId
    val list = lists.firstOrNull { it.id == listId }
    val lockable = state.keyOnPhone && list?.kind == "personal"
    val encrypt = lockable && encrypted

    fun line(text: String) {
        val reading = draft.reading
        draft =
            draft.copy(
                line = text,
                reading = reading?.copy(tokens = carriedTokens(reading.tokens, draft.line, text)),
            )
        prefs.edit().putString(KEPT_LINE, text).apply()
        hint = null
    }

    fun words(value: TextFieldValue) {
        val changed = value.text != field.text
        field = value
        if (changed) line(value.text)
    }
    LaunchedEffect(Unit) { if (draft.line != field.text) line(field.text) }
    LaunchedEffect(field.text, encrypt, described) {
        val text = field.text
        // An encrypted line is never sent to the server's reader.
        if (text.isBlank() || encrypt || described) {
            draft = draft.copy(reading = null)
            return@LaunchedEffect
        }
        delay(READ_DELAY_MS)
        store.preview(text, place.listId)?.let { draft = draft.copy(line = text, reading = it) }
    }
    // A todo the server refused comes back into the line, unless the next one is being typed there.
    LaunchedEffect(state.refusedLine) {
        state.refusedLine?.let {
            if (field.text.isBlank()) words(TextFieldValue(it, TextRange(it.length)))
            store.refusedLineTaken()
        }
    }

    fun emptied() {
        field = TextFieldValue()
        body = ""
        described = false
        draft = NewTodo("", place = place, picks = AddPicks(list = draft.picks.list))
        prefs
            .edit()
            .remove(KEPT_LINE)
            .remove(KEPT_BODY)
            .apply()
    }

    fun send() {
        val text = field.text.trim()
        if (text.isEmpty() || working) return
        if (!described) {
            val lines = text.lines().filter { it.isNotBlank() }
            val made =
                if (lines.size > 1 && !encrypt) {
                    store.addLines(lines, place.copy(listId = listId ?: place.listId))
                } else {
                    // Nothing waits for the server: a line it has not read yet goes out as it is typed.
                    val read = draft.reading?.takeIf { draft.line == field.text }
                    store.add(draft.copy(line = text, reading = read, body = body, encrypt = encrypt))
                }
            made?.let {
                added = it
                emptied()
            }
            return
        }
        working = true
        graph.appScope.launch {
            val made = store.addDescribed(text, place.copy(listId = listId ?: place.listId))
            working = false
            if (made == null) {
                // The words stay; the next press adds them as they are.
                described = false
                hint = R.string.todos_describe_failed
            } else {
                added = made
                emptied()
            }
        }
    }

    val files =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { picked ->
            graph.appScope.launch {
                val read = PickedFiles.read(context, picked)
                read.forEach { file ->
                    val blob = store.upload(file.bytes, file.contentType)
                    if (blob != null) draft = draft.copy(files = draft.files + NewFile(file.filename, blob))
                }
                if (draft.files.size < picked.size) hint = R.string.todos_file_failed
            }
        }

    PaiSheet(onClose) {
        Column(Modifier.padding(horizontal = 16.dp).testTag(TodosTags.ADD_SHEET)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                PaiChip(
                    list?.name ?: stringResource(R.string.todos_list),
                    icon = list?.let { todoIcon(TodoLook.of(it).icon) } ?: PaiIcons.person,
                    dropdown = true,
                ) { picker = Picker.List }
                if (lockable) {
                    PaiChip(
                        stringResource(R.string.e2e_encrypted),
                        Modifier.testTag(TodosTags.ENCRYPT_NEW),
                        icon = PaiIcons.lock,
                        selected = encrypted,
                    ) {
                        encrypted = !encrypted
                        prefs.edit().putBoolean(ENCRYPT_NEW, encrypted).apply()
                    }
                }
                added?.let { done ->
                    AddedNote(done) {
                        actions.undo(done.changeId)
                        added = null
                    }
                }
            }
            AddLine(
                field,
                ::words,
                if (encrypt) emptyList() else draft.tokens.filter { draft.line == field.text },
                look,
                ::send,
            )
            if (field.text.codePointCount(0, field.text.length) > NewTodo.TITLE_LIMIT) {
                Hint(stringResource(R.string.todos_title_long))
            }
            hint?.let { Hint(stringResource(it)) }
            if (full) {
                PaiField(
                    body,
                    {
                        body = it
                        prefs.edit().putString(KEPT_BODY, it).apply()
                    },
                    stringResource(R.string.todos_description_hint),
                    Modifier.padding(top = 8.dp, bottom = 12.dp).testTag(TodosTags.ADD_BODY),
                    singleLine = false,
                    minHeight = 140.dp,
                )
            }
        }
        if (described) {
            ChipRow {
                PaiChip(
                    stringResource(if (working) R.string.todos_describe_working else R.string.todos_describe),
                    icon = PaiIcons.autoAwesome,
                    hue = PaiHue.Violet,
                    onRemove = if (working) null else ({ described = false }),
                )
            }
        } else {
            // In the full form how soon and the desk show as their own selected chips below.
            val shownBelow = if (full) setOf(AddField.Horizon, AddField.Desk) else emptySet()
            NewTodoChips(draft, look.today.toString(), look, shownBelow) { field, tag ->
                draft = draft.without(field, tag)
            }
        }
        if (full) {
            ChipRow(Modifier.padding(top = 4.dp)) {
                listOf(TodoHorizon.Now, TodoHorizon.Week, TodoHorizon.Soon).forEach { horizon ->
                    val chosen = draft.preview(look.today.toString(), null).horizon == horizon
                    PaiChip(
                        TodoWords.horizon(context, horizon),
                        icon = PaiIcons.radioButtonUnchecked,
                        selected = chosen,
                    ) {
                        draft =
                            if (chosen) {
                                draft.without(AddField.Horizon)
                            } else {
                                draft.copy(picks = draft.picks.copy(horizon = horizon))
                            }
                    }
                }
                PaiChip(stringResource(R.string.todos_desk), icon = PaiIcons.keep, selected = draft.picks.desk) {
                    draft = draft.copy(picks = draft.picks.copy(desk = !draft.picks.desk))
                }
                PaiChip(stringResource(R.string.todos_when), icon = PaiIcons.event, dropdown = true) {
                    picker = Picker.When
                }
                PaiChip(stringResource(R.string.todos_reminder), icon = Sign.Reminder.icon, dropdown = true) {
                    picker = Picker.Reminder
                }
                PaiChip(stringResource(R.string.todos_tags), icon = PaiIcons.sell, dropdown = true) {
                    picker = Picker.Tags
                }
                PaiChip(
                    stringResource(R.string.todos_one_deadline),
                    Modifier.testTag(TodosTags.field("add-deadline")),
                    icon = PaiIcons.flag,
                    dropdown = true,
                ) { picker = Picker.Deadline }
                PaiChip(
                    stringResource(R.string.todos_one_repeat),
                    Modifier.testTag(TodosTags.field("add-repeat")),
                    icon = PaiIcons.repeat,
                    dropdown = true,
                ) { picker = Picker.Repeat }
            }
        }
        if (recording) {
            RecordingBar(
                graph,
                connection,
                "todo-add",
                onWords = { words(TextFieldValue(it, TextRange(it.length))) },
                onEnd = { kept ->
                    recording = false
                    described = kept && field.text.isNotBlank()
                },
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        } else {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    val tint = PaiColors.current.on2
                    // The full form has these as chips with their words.
                    if (!full) {
                        PaiIconButton(
                            PaiIcons.event,
                            stringResource(R.string.todos_when),
                            { picker = Picker.When },
                            tint = tint,
                        )
                        PaiIconButton(
                            Sign.Reminder.icon,
                            stringResource(R.string.todos_reminder),
                            { picker = Picker.Reminder },
                            tint = tint,
                        )
                        PaiIconButton(
                            PaiIcons.sell,
                            stringResource(R.string.todos_tags),
                            { picker = Picker.Tags },
                            tint = tint,
                        )
                    }
                    PaiIconButton(
                        PaiIcons.attachFile,
                        stringResource(R.string.todos_file),
                        { files.launch(arrayOf("*/*")) },
                        tint = tint,
                    )
                    PaiIconButton(
                        PaiIcons.mic,
                        stringResource(R.string.todos_describe_it),
                        { recording = true },
                        tint = tint,
                        enabled = !encrypt,
                    )
                    PaiIconButton(
                        PaiIcons.openInFull,
                        stringResource(if (full) R.string.todos_add_less else R.string.todos_add_full),
                        { full = !full },
                        Modifier.testTag(TodosTags.ADD_FULL),
                        tint = if (full) PaiColors.current.accentText else tint,
                    )
                }
                PaiCircleButton(
                    PaiIcons.arrowUpward,
                    stringResource(R.string.todos_add),
                    ::send,
                    Modifier.testTag(TodosTags.ADD_SEND),
                    enabled = field.text.isNotBlank() && !working,
                )
            }
        }
    }

    val shown = draft.preview(look.today.toString(), null)
    when (picker) {
        Picker.When ->
            WhenSheet(shown.whenDay, look.today, { choice ->
                draft =
                    when (choice) {
                        is DayChoice.On ->
                            draft.copy(picks = draft.picks.copy(day = choice.day, someday = false))
                        DayChoice.Someday ->
                            draft.without(AddField.Day).let { it.copy(picks = it.picks.copy(someday = true)) }
                        DayChoice.None -> draft.without(AddField.Day)
                    }
            }) { picker = null }
        Picker.Reminder ->
            ReminderSheet(shown.whenDay, look.today, TodoReminders.proposed(shown.whenDay), { choice ->
                val id = UUID.randomUUID().toString()
                val nudge =
                    when (choice) {
                        ReminderChoice.AtItsTime -> reminderBefore(id, 0)
                        is ReminderChoice.At -> reminderAt(id, choice.date, choice.time)
                    }
                draft = draft.copy(picks = draft.picks.copy(nudges = listOf(nudge)))
            }) { picker = null }
        Picker.Tags ->
            TagSheet(
                me
                    ?.tags
                    .orEmpty()
                    .sortedBy { it.name.lowercase() }
                    .map { it.name }
                    .distinctBy { it.lowercase() },
                shown.tags.toSet(),
                look.tags,
                { add, remove ->
                    val less = remove.fold(draft) { todo, tag -> todo.without(AddField.Tag, tag) }
                    draft = less.copy(picks = less.picks.copy(tags = (less.picks.tags + add).distinct()))
                },
                { picker = null },
            )
        Picker.List ->
            ListSheet(lists, listId, { draft = draft.copy(picks = draft.picks.copy(list = it)) }, { picker = null })
        Picker.Deadline ->
            DeadlineSheet(shown.deadline, look.today, { deadline ->
                draft =
                    if (deadline == null) {
                        draft.without(AddField.Deadline)
                    } else {
                        draft.copy(picks = draft.picks.copy(deadline = deadline))
                    }
            }) { picker = null }
        Picker.Repeat ->
            RepeatSheet(
                repeatOf(shown),
                shown.whenDay?.let { runCatching { LocalDate.parse(it.date) }.getOrNull() } ?: look.today,
                { rule ->
                    draft =
                        if (rule == null) {
                            draft.without(AddField.Repeat)
                        } else {
                            draft.copy(picks = draft.picks.copy(repeat = rule, someday = false))
                        }
                },
                { picker = null },
            )
        null -> Unit
    }
}

@Composable
private fun AddedNote(
    added: Added,
    onUndo: () -> Unit,
) {
    val green = PaiColors.current.green.text
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        PaiIcon(PaiIcons.checkCircle, null, tint = green, size = 16.dp)
        Text(
            if (added.count == 1) {
                stringResource(R.string.todos_added, added.title)
            } else {
                stringResource(R.string.todos_added_many, added.count)
            },
            style = PaiType.meta,
            color = green,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
        )
        PaiButton(
            stringResource(R.string.todos_undo),
            onUndo,
            Modifier.testTag(TodosTags.ADD_UNDO),
            style = PaiButtonStyle.Text,
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = PaiType.meta, color = PaiColors.current.on2, modifier = Modifier.padding(bottom = 4.dp))
}

private fun tokenColors(
    token: TodoParseToken,
    look: TodoRowLook,
    tokens: PaiTokens,
    tag: PaiHueColors,
): PaiHueColors =
    when (NewTodo.fieldOf(token)) {
        AddField.Tag -> tag
        AddField.Day -> tokens.sky
        AddField.Deadline -> tokens.red
        AddField.Horizon -> tokens.rose
        else -> tokens.violet
    }

/** How many lines of the text show before it scrolls. */
private const val SHOWN_LINES = 5

/** The line itself, on the sheet without a box: the words that became fields are lit in the colour of their meaning. */
@Composable
private fun AddLine(
    value: TextFieldValue,
    onValue: (TextFieldValue) -> Unit,
    tokens: List<TodoParseToken>,
    look: TodoRowLook,
    onSend: () -> Unit,
) {
    val colors = PaiColors.current
    val lit = tokens.map { it to tokenColors(it, look, colors, look.tags.of(NewTodo.nameOf(it)).colors) }
    val hint = stringResource(R.string.todos_add_line)
    val style = PaiType.title.written.copy(fontWeight = FontWeight.Medium, color = colors.on)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicTextField(
        value,
        onValue,
        textStyle = style,
        cursorBrush = SolidColor(colors.accentText),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        visualTransformation = Lit(lit.map { (token, hue) -> token to hue.text }),
        onTextLayout = { layout = it },
        modifier =
            Modifier
                .fillMaxWidth()
                // The field scrolls as a whole, so the light stays under its words.
                .heightIn(max = with(LocalDensity.current) { (style.lineHeight * SHOWN_LINES).toDp() } + 20.dp)
                .verticalScroll(rememberScrollState())
                .padding(vertical = 10.dp)
                // A real keyboard's Return adds as the one on the screen does.
                .onPreviewKeyEvent {
                    val sends = it.key == Key.Enter && !it.isShiftPressed
                    if (sends && it.type == KeyEventType.KeyDown) onSend()
                    sends
                }.focusWhenShown()
                .testTag(TodosTags.ADD_FIELD)
                .semantics { contentDescription = hint },
        decorationBox = { inner ->
            Box(
                Modifier.drawBehind {
                    val drawn = layout?.takeIf { it.layoutInput.text.text == value.text } ?: return@drawBehind
                    lit.forEach { (token, hue) ->
                        val end = token.end.coerceAtMost(value.text.length)
                        if (token.start >= end) return@forEach
                        for (line in drawn.getLineForOffset(token.start)..drawn.getLineForOffset(end - 1)) {
                            val from = maxOf(token.start, drawn.getLineStart(line))
                            val to = minOf(end, drawn.getLineEnd(line, visibleEnd = true))
                            val left = drawn.getHorizontalPosition(from, true) - 3.dp.toPx()
                            val right = drawn.getBoundingBox(to - 1).right + 3.dp.toPx()
                            drawRoundRect(
                                hue.container,
                                Offset(left, drawn.getLineTop(line)),
                                Size(right - left, drawn.getLineBottom(line) - drawn.getLineTop(line)),
                                CornerRadius(7.dp.toPx()),
                            )
                        }
                    }
                },
            ) {
                if (value.text.isEmpty()) Text(hint, style = style, color = colors.on3)
                inner()
            }
        },
    )
}

/** Colours the words of a line without changing a letter of it. */
private data class Lit(
    val words: List<Pair<TodoParseToken, Color>>,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val spans =
            words.mapNotNull { (token, color) ->
                val end = token.end.coerceAtMost(text.length)
                if (token.start >= end) null else AnnotatedString.Range(SpanStyle(color = color), token.start, end)
            }
        return TransformedText(AnnotatedString(text.text, spans), OffsetMapping.Identity)
    }
}

/** What the new todo will hold, each with the X that leaves it out. */
@Composable
internal fun NewTodoChips(
    draft: NewTodo,
    today: String,
    look: TodoRowLook,
    leaveOut: Set<AddField> = emptySet(),
    onRemove: (AddField, tag: String?) -> Unit,
) {
    val context = LocalContext.current
    val todo = draft.preview(today, null)
    val chips =
        buildList<@Composable () -> Unit> {
            val day = todo.whenDay
            if (day != null || todo.someday) {
                val tone =
                    day
                        ?.let {
                            runCatching {
                                LocalDate.parse(
                                    it.date,
                                )
                            }.getOrNull()
                        }?.let { TodoDates.tone(it, look.today) }
                val words = day?.let { TodoWords.planned(context, it, look.today) }
                add {
                    PaiChip(
                        words ?: stringResource(R.string.todos_someday),
                        icon = PaiIcons.event,
                        hue = tone.hue(),
                        onRemove = { onRemove(AddField.Day, null) },
                    )
                }
            }
            todo.deadline?.let { due ->
                val words =
                    runCatching {
                        TodoWords.day(
                            context,
                            LocalDate.parse(due.date),
                            look.today,
                        )
                    }.getOrDefault(due.date)
                add {
                    PaiChip(
                        stringResource(R.string.todos_deadline_on, words),
                        icon = PaiIcons.flag,
                        hue = PaiHue.Red,
                        onRemove = { onRemove(AddField.Deadline, null) },
                    )
                }
            }
            repeatOf(todo)?.let { rule ->
                add {
                    PaiChip(
                        TodoWords.repeat(context, rule),
                        icon = PaiIcons.repeat,
                        onRemove = { onRemove(AddField.Repeat, null) },
                    )
                }
            }
            if (todo.horizon != TodoHorizon.Whenever && AddField.Horizon !in leaveOut) {
                add {
                    PaiChip(TodoWords.horizon(context, todo.horizon), onRemove = { onRemove(AddField.Horizon, null) })
                }
            }
            todo.tags.forEach { tag ->
                add {
                    PaiChip(
                        TodoLook.leaf(tag),
                        icon = PaiIcons.sell,
                        ownColors = look.tags.of(tag).colors,
                        onRemove = { onRemove(AddField.Tag, tag) },
                    )
                }
            }
            val reminders = draft.reminders(today)
            if (reminders.isNotEmpty()) {
                add {
                    PaiChip(
                        if (reminders.size == 1) {
                            val at = momentOf(reminders[0], todo, look.today)
                            stringResource(R.string.todos_reminder_chip, at)
                        } else {
                            pluralStringResource(R.plurals.todos_one_reminders, reminders.size, reminders.size)
                        },
                        icon = Sign.Reminder.icon,
                        onRemove = { onRemove(AddField.Reminder, null) },
                    )
                }
            }
            if (todo.onDesk && AddField.Desk !in leaveOut) {
                add {
                    PaiChip(
                        stringResource(R.string.todos_desk),
                        icon = PaiIcons.keep,
                        onRemove = { onRemove(AddField.Desk, null) },
                    )
                }
            }
            draft.files.forEach { file -> add { PaiChip(file.name, icon = PaiIcons.attachFile) } }
        }
    if (chips.isNotEmpty()) ChipRow(Modifier.testTag(TodosTags.ADD_CHIPS)) { chips.forEach { it() } }
}

private fun DayTone?.hue(): PaiHue? =
    when (this) {
        DayTone.Late -> PaiHue.Red
        DayTone.Today -> PaiHue.Amber
        DayTone.Soon -> PaiHue.Sky
        else -> null
    }

/** The device's choice, on the todos preferences, whether new todos in a personal list are added encrypted. */
internal const val ENCRYPT_NEW = "encrypt_new"
private const val KEPT_LINE = "add_line"
private const val KEPT_BODY = "add_body"

/** How long the line has to be quiet before the server reads it. */
private const val READ_DELAY_MS = 350L
