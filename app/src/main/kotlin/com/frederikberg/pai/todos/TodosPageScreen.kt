package com.frederikberg.pai.todos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoParseToken
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.TodoSection
import java.time.LocalDate

/** What a page draws; the route fills it from the store. */
data class TodosPageUi(
    val title: String,
    val sections: List<TodoSection>,
    val loaded: Boolean,
    val failed: Boolean,
    val hidden: Int,
    val queued: Int,
    /** Whether an add line is offered; false for a list the person may only read. */
    val canAdd: Boolean,
    val readOnlyList: Boolean,
    /** Whether new todos are added encrypted; null when the add line offers no choice. */
    val encryptNew: Boolean? = null,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodosPageScreen(
    ui: TodosPageUi,
    today: LocalDate,
    draft: String,
    chips: List<TodoParseToken>,
    canTick: (TodoRow) -> Boolean,
    onDraft: (String) -> Unit,
    onAdd: () -> Unit,
    onTick: (TodoRow) -> Unit,
    onOpen: (TodoRow) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onEncryptNew: () -> Unit = {},
) {
    Scaffold(
        topBar = { TodosTopBar(ui.title, onBack) },
        bottomBar = {
            if (ui.canAdd) {
                AddLine(
                    stringResource(
                        if (ui.encryptNew ==
                            true
                        ) {
                            R.string.e2e_add_encrypted_hint
                        } else {
                            R.string.todos_add_hint
                        },
                    ),
                    draft,
                    chips,
                    onDraft,
                    onAdd,
                    TodosTags.ADD_FIELD,
                    encrypt = ui.encryptNew,
                    onEncrypt = onEncryptNew,
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).testTag(TodosTags.PAGE)) {
            if (ui.queued > 0) {
                Text(
                    pluralStringResource(R.plurals.todos_waiting, ui.queued, ui.queued),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            if (ui.readOnlyList) {
                Text(
                    stringResource(R.string.todos_read_only),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            val empty = ui.sections.all { it.rows.isEmpty() }
            when {
                ui.failed && empty ->
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(R.string.todos_load_failed))
                        Button(onClick = onRetry, modifier = Modifier.testTag(TodosTags.RETRY)) {
                            Text(stringResource(R.string.todos_retry))
                        }
                    }
                ui.loaded && empty ->
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(stringResource(R.string.todos_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                else ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        ui.sections.forEach { section ->
                            section.label?.let { label ->
                                item(key = "h-$label") {
                                    Text(
                                        label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                                    )
                                }
                            }
                            items(section.rows, key = { it.todo.id }) { row ->
                                TodoRowItem(
                                    row = row,
                                    today = today,
                                    canTick = canTick(row),
                                    onTick = { onTick(row) },
                                    onOpen = { onOpen(row) },
                                    // When the tick grace ends, the ticked rows fade out and the rest move up.
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }
                        if (ui.hidden > 0) {
                            item(key = "more") {
                                val shown = ui.sections.sumOf { it.rows.size }
                                Text(
                                    stringResource(R.string.todos_more, shown, shown + ui.hidden),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
            }
        }
    }
}

/**
 * The line a todo is typed into, with the words the server recognised shown before it is sent. [encrypt] adds a
 * lock that switches between adding encrypted todos and plain ones; null leaves it out.
 */
@Composable
fun AddLine(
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

/** A view or list that is not among the person's. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodosPageMissing(
    title: String,
    onBack: () -> Unit,
) {
    Scaffold(topBar = { TodosTopBar(title, onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.todos_page_missing), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
