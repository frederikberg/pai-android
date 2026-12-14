package com.frederikberg.pai.openitems

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.kit.openitems.ItemWords
import com.frederikberg.pai.kit.openitems.ItemWords.Answer
import com.frederikberg.pai.kit.openitems.OpenItemDraftState
import com.frederikberg.pai.kit.openitems.OpenItemsStore
import com.frederikberg.pai.kit.openitems.isPicked
import com.frederikberg.pai.kit.openitems.ownWords
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.markdown.MarkdownText
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.launch

object OpenItemTags {
    private fun key(item: OpenItem) = item.label ?: item.id

    fun card(item: OpenItem) = "open-item-${key(item)}"

    fun option(
        item: OpenItem,
        option: String,
    ) = "open-item-${key(item)}-option-$option"

    fun ownWords(item: OpenItem) = "open-item-${key(item)}-own-words"

    fun todo(item: OpenItem) = "open-item-${key(item)}-todo"

    fun dismiss(item: OpenItem) = "open-item-${key(item)}-dismiss"

    fun transfer(item: OpenItem) = "open-item-${key(item)}-transfer"

    fun undo(item: OpenItem) = "open-item-${key(item)}-undo"

    const val OWN_WORDS_FIELD = "own-words-field"
    const val OWN_WORDS_SAVE = "own-words-save"
    const val OWN_WORDS_REMOVE = "own-words-remove"
}

/** The words a closed-here item's notice says, and its Undo, resolved once by the caller. */
class ClosingWords(
    val madeTodo: String,
    val dismissed: String,
    val undo: String,
)

/**
 * One open item wired to the connection's store: the card a reply, the pin and the Open items list
 * all draw. A tap on an offered answer stores the pick on the server; Todo and Dismiss close the item
 * and say so with an Undo.
 */
@Composable
fun OpenItemCardRoute(
    graph: AppGraph,
    connection: Connection,
    item: OpenItem,
    modifier: Modifier = Modifier,
    contextAlwaysShown: Boolean = false,
) {
    val store = graph.openItems(connection)
    val state by store.state.collectAsState()
    var transferring by rememberSaveable(item.id) { mutableStateOf(false) }
    val words =
        ClosingWords(
            stringResource(R.string.openitems_made_todo),
            stringResource(R.string.openitems_dismissed),
            stringResource(R.string.openitems_undo),
        )
    OpenItemCard(
        item = item,
        draftState = OpenItemDraftState.of(item, state::lineOf),
        busy = item.id in state.busy,
        contextAlwaysShown = contextAlwaysShown,
        onChoose = { store.choose(item, it) },
        onOwnWords = { store.pick(item, it) },
        onClose = { closing ->
            graph.appScope.launch {
                if (store.close(item, closing).await()) {
                    val text = if (closing == OpenItemsStore.Closing.Todo) words.madeTodo else words.dismissed
                    graph.notices.show(text, words.undo) { store.reopen(item) }
                }
            }
        },
        onUndo = { store.reopen(item) },
        onTransfer = { transferring = true },
        modifier = modifier,
    )
    if (transferring) {
        TransferSheet(graph, connection, item, onDismiss = { transferring = false })
    }
}

/**
 * An open item, a decision (`D7`) or a suggestion (`S7`), the same card wherever it is answered. Its
 * answers are the agent's options (a suggestion's is Do it), Other…, Todo and Dismiss. Nothing reaches
 * a composer from here: Add to message does that. In a list the title unfolds the context; inside a
 * reply ([contextAlwaysShown]) the context is always there.
 */
@Composable
fun OpenItemCard(
    item: OpenItem,
    draftState: OpenItemDraftState,
    busy: Boolean,
    contextAlwaysShown: Boolean,
    onChoose: (String) -> Unit,
    onOwnWords: (String?) -> Unit,
    onClose: (OpenItemsStore.Closing) -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier,
    /** Moves the item to another session; null leaves Transfer out. */
    onTransfer: (() -> Unit)? = null,
) {
    var contextShown by rememberSaveable(item.id) { mutableStateOf(false) }
    var editingOwnWords by rememberSaveable(item.id) { mutableStateOf(false) }
    val warn = PaiColors.roles.warn
    val border = if (draftState == OpenItemDraftState.None) MaterialTheme.colorScheme.outlineVariant else warn
    val showsContext = item.context.isNotBlank() && (contextAlwaysShown || contextShown)
    Surface(
        modifier = modifier.fillMaxWidth().testTag(OpenItemTags.card(item)),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, border),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ItemWords.head(item),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (item.blocks &&
                    item.state == OpenItemState.Open
                ) {
                    Chip(stringResource(R.string.openitems_blocks), PaiColors.roles.error)
                }
            }
            val unfolds = !contextAlwaysShown && item.context.isNotBlank()
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                modifier = if (unfolds) Modifier.clickable { contextShown = !contextShown } else Modifier,
            )
            if (showsContext) MarkdownText(item.context)
            when (item.state) {
                OpenItemState.Open ->
                    OpenContent(
                        item,
                        draftState,
                        busy,
                        onChoose,
                        onOpenOwnWords = { editingOwnWords = true },
                        onClose,
                        onTransfer,
                    )
                OpenItemState.Dismissed, OpenItemState.Todo ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(
                                if (item.state ==
                                    OpenItemState.Todo
                                ) {
                                    R.string.openitems_made_todo
                                } else {
                                    R.string.openitems_dismissed
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = onUndo, modifier = Modifier.testTag(OpenItemTags.undo(item))) {
                            Text(stringResource(R.string.openitems_undo))
                        }
                    }
                else ->
                    Text(
                        ItemWords.closedPhrase(item).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (item.state ==
                                OpenItemState.Answered
                            ) {
                                PaiColors.roles.dotDone
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
            }
        }
    }
    if (editingOwnWords) {
        OwnWordsDialog(
            item = item,
            onSave = {
                onOwnWords(it)
                editingOwnWords = false
            },
            onRemove = {
                onOwnWords(null)
                editingOwnWords = false
            },
            onCancel = { editingOwnWords = false },
        )
    }
}

@Composable
private fun OpenContent(
    item: OpenItem,
    draftState: OpenItemDraftState,
    busy: Boolean,
    onChoose: (String) -> Unit,
    onOpenOwnWords: () -> Unit,
    onClose: (OpenItemsStore.Closing) -> Unit,
    onTransfer: (() -> Unit)?,
) {
    val recommended = stringResource(R.string.openitems_recommended)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in ItemWords.answers(item, offersTransfer = onTransfer != null).chunked(ANSWER_COLUMNS)) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (answer in row) {
                    val look = answerLook(item, answer)
                    AnswerButton(
                        label =
                            when (answer) {
                                is Answer.Option -> ItemWords.optionLabel(item, answer.text, recommended)
                                Answer.OwnWords -> stringResource(R.string.openitems_other)
                                Answer.Todo -> stringResource(R.string.openitems_todo)
                                Answer.Dismiss -> stringResource(R.string.openitems_dismiss)
                                Answer.Transfer -> stringResource(R.string.openitems_transfer)
                            },
                        selected = look.selected,
                        enabled = !busy,
                        tag = look.tag,
                        onClick = {
                            when (answer) {
                                is Answer.Option -> onChoose(answer.text)
                                Answer.OwnWords -> onOpenOwnWords()
                                Answer.Todo -> onClose(OpenItemsStore.Closing.Todo)
                                Answer.Dismiss -> onClose(OpenItemsStore.Closing.Dismissed)
                                Answer.Transfer -> onTransfer?.invoke()
                            }
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
                if (row.size < ANSWER_COLUMNS) Spacer(Modifier.weight((ANSWER_COLUMNS - row.size).toFloat()))
            }
        }
        val status = statusText(item, draftState)
        if (status != null) {
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (draftState ==
                        OpenItemDraftState.None
                    ) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        PaiColors.roles.warn
                    },
            )
        }
    }
}

private const val ANSWER_COLUMNS = 2

private class AnswerLook(
    val selected: Boolean,
    val tag: String,
)

private fun answerLook(
    item: OpenItem,
    answer: Answer,
): AnswerLook =
    when (answer) {
        is Answer.Option -> AnswerLook(item.isPicked(answer.text), OpenItemTags.option(item, answer.text))
        Answer.OwnWords -> AnswerLook(item.ownWords != null, OpenItemTags.ownWords(item))
        Answer.Todo -> AnswerLook(false, OpenItemTags.todo(item))
        Answer.Dismiss -> AnswerLook(false, OpenItemTags.dismiss(item))
        Answer.Transfer -> AnswerLook(false, OpenItemTags.transfer(item))
    }

@Composable
private fun statusText(
    item: OpenItem,
    draftState: OpenItemDraftState,
): String? =
    when (draftState) {
        OpenItemDraftState.InMessage -> stringResource(R.string.openitems_in_message)
        is OpenItemDraftState.Changed -> stringResource(R.string.openitems_changed_since_added, draftState.line)
        OpenItemDraftState.None -> item.pick?.let { stringResource(R.string.openitems_picked_not_in_message, it) }
    }

@Composable
private fun AnswerButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val warn = PaiColors.roles.warn
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) warn.copy(alpha = SELECTED_FILL) else MaterialTheme.colorScheme.surfaceContainer,
        border =
            BorderStroke(
                if (selected) 2.dp else 1.dp,
                if (selected) warn else MaterialTheme.colorScheme.outline,
            ),
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .semantics {
                    this.selected = selected
                    role = Role.Button
                }.testTag(tag),
    ) {
        Box(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private const val SELECTED_FILL = 0.25f

@Composable
internal fun Chip(
    text: String,
    color: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, color),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/**
 * Other… on an open item card: the reader's own words in a dialog with a multi-line field, stored as
 * the item's pick once saved. A dialog rather than a field inside the card, so typing never changes
 * the height of a card inside a list. Leaving it by Back or a tap outside keeps what was typed open
 * when there is something unsaved; Cancel is the way to discard it.
 */
@Composable
private fun OwnWordsDialog(
    item: OpenItem,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    var text by rememberSaveable(item.id) { mutableStateOf(item.ownWords.orEmpty()) }
    val changed = text != item.ownWords.orEmpty()
    Dialog(
        onDismissRequest = { if (!changed) onCancel() },
        properties = DialogProperties(dismissOnClickOutside = !changed),
    ) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            OwnWordsForm(item, text, { text = it }, onSave, onRemove, onCancel)
        }
    }
}

/** The dialog's content: what the answer is for, the field, Remove while an own-words pick exists, Cancel and Save. */
@Composable
internal fun OwnWordsForm(
    item: OpenItem,
    text: String,
    onText: (String) -> Unit,
    onSave: (String) -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    val current = item.ownWords
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            item.label?.let { stringResource(R.string.openitems_own_words_title, it) }
                ?: stringResource(R.string.openitems_own_words_title_generic),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            item.title,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 3,
        )
        OutlinedTextField(
            value = text,
            onValueChange = onText,
            minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag(OpenItemTags.OWN_WORDS_FIELD),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (current != null) {
                TextButton(onClick = onRemove, modifier = Modifier.testTag(OpenItemTags.OWN_WORDS_REMOVE)) {
                    Text(stringResource(R.string.openitems_own_words_remove), color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onCancel) { Text(stringResource(R.string.openitems_own_words_cancel)) }
            // Blank words take out an own-words pick and leave an option's pick alone.
            TextButton(
                onClick = { onSave(text) },
                enabled = current != null || text.isNotBlank(),
                modifier = Modifier.testTag(OpenItemTags.OWN_WORDS_SAVE),
            ) { Text(stringResource(R.string.openitems_own_words_save)) }
        }
    }
}
