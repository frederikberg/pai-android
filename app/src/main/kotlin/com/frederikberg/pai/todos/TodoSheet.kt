package com.frederikberg.pai.todos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoParseAnswer
import com.frederikberg.pai.contract.TodoParseToken
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.kit.todos.TodosStore
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import kotlinx.coroutines.delay
import java.time.LocalDate

/**
 * One todo opened over its page: title (renamed in place), what is known about it, its description as
 * text, whether it is encrypted, and its subtasks with a line to add another. An encrypted todo shows its
 * words when this phone holds the key, and says how to read it when it does not.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoSheet(
    state: TodosState,
    ref: String,
    listName: (Todo) -> String?,
    canWrite: (Todo) -> Boolean,
    canChange: (Todo) -> Boolean,
    today: LocalDate,
    draft: String,
    chips: List<TodoParseToken>,
    onDraft: (String) -> Unit,
    onAddSubtask: (Todo) -> Unit,
    onTick: (Todo) -> Unit,
    onRename: (Todo, String) -> Unit,
    onOpenChild: (Todo) -> Unit,
    onDismiss: () -> Unit,
    /** Whether [Todo] may be encrypted: it is in the person's own personal list. */
    encryptable: (Todo) -> Boolean = { false },
    /** Whether new subtasks are added encrypted; null when the line offers no choice. */
    encryptNew: Boolean? = null,
    onEncryptNew: () -> Unit = {},
    onSetEncrypted: (Todo, Boolean) -> Unit = { _, _ -> },
    onOpenEncryption: () -> Unit = {},
) {
    // Half open, everything below the fold is off the screen, where making room for the keyboard lifts nothing.
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        val detail = state.details[ref]
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(
                    rememberScrollState(),
                ).padding(horizontal = 8.dp)
                .testTag(TodosTags.SHEET),
        ) {
            if (detail == null) {
                val words = if (ref in state.detailFailed) R.string.todos_sheet_failed else R.string.todos_sheet_loading
                Text(stringResource(words), modifier = Modifier.padding(16.dp))
                return@Column
            }
            val todo = detail.todo
            val row = TodoRows.rowOf(todo, state)
            val writable = canWrite(todo)
            var editing by rememberSaveable(todo.id) { mutableStateOf(false) }
            var text by rememberSaveable(todo.id, row.title) { mutableStateOf(row.title) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tick(row, canChange(todo), { onTick(todo) }, size = 28.dp)
                if (row.encrypted && !editing) EncryptedMark(Modifier.padding(end = 6.dp))
                if (editing) {
                    OutlinedTextField(text, { text = it }, Modifier.weight(1f), singleLine = true)
                    TextButton(onClick = {
                        editing = false
                        onRename(todo, text)
                    }) { Text(stringResource(R.string.todos_save)) }
                } else {
                    Text(
                        row.title,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                    )
                    if (writable && !row.locked) {
                        TextButton(
                            onClick = { editing = true },
                        ) { Text(stringResource(R.string.todos_edit_title)) }
                    }
                }
            }
            val facts = TodoRows.meta(todo, today).filterNot { it.startsWith("in ") || it.endsWith(" subtasks") }
            val where = listName(todo)?.let { stringResource(R.string.todos_in_list, it) }
            val line = (listOfNotNull(where) + facts).joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (row.locked) {
                Text(
                    stringResource(R.string.e2e_locked_text),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
                TextButton(onClick = onOpenEncryption, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(stringResource(R.string.e2e_open_settings))
                }
            } else {
                TodoRows.bodyOf(todo, state)?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp))
                }
            }
            if (encryptable(todo) && !row.locked) {
                EncryptRow(
                    encrypted = row.encrypted,
                    keyOnPhone = state.keyOnPhone,
                    onSet = { onSetEncrypted(todo, it) },
                    onOpenEncryption = onOpenEncryption,
                )
            }
            val children = detail.children.orEmpty()
            if (children.isNotEmpty() || writable) {
                Text(
                    stringResource(R.string.todos_subtasks),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                children.forEach { child ->
                    TodoRowItem(
                        row = TodoRows.rowOf(child, state),
                        look = TodoRowLook.of(state.me),
                        showParent = false,
                        canTick = canChange(child),
                        onTick = { onTick(child) },
                        onOpen = { onOpenChild(child) },
                    )
                }
            }
            if (writable && todo.status.isOpen) {
                AddLine(
                    stringResource(
                        if (encryptNew == true) R.string.e2e_add_encrypted_hint else R.string.todos_add_subtask_hint,
                    ),
                    draft,
                    chips,
                    onDraft,
                    { onAddSubtask(todo) },
                    TodosTags.SUBTASK_FIELD,
                    encrypt = encryptNew,
                    onEncrypt = onEncryptNew,
                )
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.padding(16.dp),
            ) { Text(stringResource(R.string.todos_close)) }
        }
    }
}

/**
 * The switch that encrypts a todo or turns encryption off, with what it means under it. Turning it off asks
 * first, since the words become readable to the server again; without the key here it says how to get it.
 */
@Composable
private fun EncryptRow(
    encrypted: Boolean,
    keyOnPhone: Boolean,
    onSet: (Boolean) -> Unit,
    onOpenEncryption: () -> Unit,
) {
    var confirmingOff by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag(TodosTags.ENCRYPT_ROW)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.e2e_encrypt),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = encrypted,
                enabled = keyOnPhone,
                onCheckedChange = { on -> if (on) onSet(true) else confirmingOff = true },
                modifier = Modifier.testTag(TodosTags.ENCRYPT_SWITCH),
            )
        }
        Text(
            stringResource(if (keyOnPhone) R.string.e2e_encrypt_note else R.string.e2e_encrypt_needs_key),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!keyOnPhone) {
            TextButton(onClick = onOpenEncryption) { Text(stringResource(R.string.e2e_open_settings)) }
        }
    }
    if (confirmingOff) {
        AlertDialog(
            onDismissRequest = { confirmingOff = false },
            title = { Text(stringResource(R.string.e2e_decrypt_title)) },
            text = { Text(stringResource(R.string.e2e_decrypt_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingOff = false
                        onSet(false)
                    },
                    modifier = Modifier.testTag(TodosTags.DECRYPT_CONFIRM),
                ) { Text(stringResource(R.string.e2e_decrypt)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingOff = false }) { Text(stringResource(R.string.e2e_cancel)) }
            },
        )
    }
}

/** The lock in front of an encrypted todo's title; read out as "Encrypted". */
@Composable
private fun EncryptedMark(modifier: Modifier = Modifier) {
    PaiIcon(PaiIcons.lock, stringResource(R.string.e2e_encrypted), modifier, size = 14.dp)
}

/**
 * The line a todo is typed into, with the words the server recognised shown before it is sent. [encrypt] adds a
 * lock that switches between adding encrypted todos and plain ones; null leaves it out.
 */
@Composable
private fun AddLine(
    hint: String,
    draft: String,
    chips: List<TodoParseToken>,
    onDraft: (String) -> Unit,
    onAdd: () -> Unit,
    tag: String,
    encrypt: Boolean? = null,
    onEncrypt: () -> Unit = {},
) {
    // Above the keyboard when it is up, else above the navigation bar: a bottom bar is not inset by its Scaffold.
    Column(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (chips.isNotEmpty()) {
            Row(Modifier.padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chips.forEach { token ->
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            token.display,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (encrypt != null) {
                val label =
                    stringResource(if (encrypt) R.string.e2e_add_encrypted_on else R.string.e2e_add_encrypted_off)
                IconToggleButton(
                    checked = encrypt,
                    onCheckedChange = { onEncrypt() },
                    modifier = Modifier.testTag(TodosTags.ENCRYPT_NEW).semantics { contentDescription = label },
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint =
                            if (encrypt) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    )
                }
            }
            OutlinedTextField(
                value = draft,
                onValueChange = onDraft,
                placeholder = { Text(hint) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { if (draft.isNotBlank()) onAdd() }),
                modifier = Modifier.weight(1f).testTag(tag),
            )
            IconButton(
                onClick = onAdd,
                enabled = draft.isNotBlank(),
                modifier = Modifier.testTag(TodosTags.ADD_SEND),
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.todos_add))
            }
        }
    }
}

/** What the server reads from the line being typed, asked a moment after the last key. */
internal class Preview(
    val chips: List<TodoParseToken>,
    val reading: TodoParseAnswer?,
)

@Composable
internal fun Preview(
    store: TodosStore,
    text: String,
    listId: String?,
): Preview {
    var answer by remember { mutableStateOf<Pair<String, TodoParseAnswer>?>(null) }
    LaunchedEffect(text, listId) {
        val line = text.trim()
        if (line.isEmpty()) {
            answer = null
            return@LaunchedEffect
        }
        delay(PREVIEW_DELAY_MS)
        answer = store.preview(line, listId)?.let { line to it }
    }
    val current = answer?.takeIf { it.first == text.trim() }?.second
    return Preview(current?.tokens.orEmpty(), current)
}

private const val PREVIEW_DELAY_MS = 400L
