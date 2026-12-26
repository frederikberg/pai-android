package com.frederikberg.pai.openitems

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.kit.openitems.OpenItemDraftState
import com.frederikberg.pai.kit.openitems.OpenItemsStore
import com.frederikberg.pai.kit.openitems.TransferCandidates
import com.frederikberg.pai.kit.openitems.isPicked
import com.frederikberg.pai.kit.openitems.isRecommended
import com.frederikberg.pai.kit.openitems.ownWords
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenu
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.markdown.MarkdownText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.launch

object OpenItemTags {
    private fun key(item: OpenItem) = item.label ?: item.id

    fun card(item: OpenItem) = "open-item-${key(item)}"

    fun option(
        item: OpenItem,
        option: String,
    ) = "open-item-${key(item)}-option-$option"

    fun send(item: OpenItem) = "open-item-${key(item)}-send"

    fun ownWords(item: OpenItem) = "open-item-${key(item)}-own-words"

    fun notNow(item: OpenItem) = "open-item-${key(item)}-not-now"

    fun collapsed(item: OpenItem) = "open-item-${key(item)}-collapsed"

    fun more(item: OpenItem) = "open-item-${key(item)}-more"

    fun todo(item: OpenItem) = "open-item-${key(item)}-todo"

    fun dismiss(item: OpenItem) = "open-item-${key(item)}-dismiss"

    fun transfer(item: OpenItem) = "open-item-${key(item)}-transfer"

    fun undo(item: OpenItem) = "open-item-${key(item)}-undo"

    const val OWN_WORDS_FIELD = "own-words-field"
    const val OWN_WORDS_SAVE = "own-words-save"
    const val OWN_WORDS_REMOVE = "own-words-remove"
}

/** What a question card asks of the store and the app around it. */
class CardActions(
    val onChoose: (String) -> Unit,
    /** Answers the owning session with what is picked, or with the words given. */
    val onSend: (words: String?) -> Unit,
    val onOwnWords: (String?) -> Unit,
    val onClose: (OpenItemsStore.Closing) -> Unit,
    val onUndo: () -> Unit,
    /** Moves the item to another session; null where it cannot. */
    val onMove: (() -> Unit)? = null,
)

/**
 * One open item wired to the connection's store: the card a reply, the strip and the Open items tab all draw.
 * Make it a todo and Dismiss close the item and say so with an Undo.
 */
@Composable
fun OpenItemCardRoute(
    graph: AppGraph,
    connection: Connection,
    item: OpenItem,
    modifier: Modifier = Modifier,
    showId: Boolean = false,
) {
    val store = graph.openItems(connection)
    val state by store.state.collectAsState()
    var moving by rememberSaveable(item.id) { mutableStateOf(false) }
    val madeTodo = stringResource(R.string.openitems_made_todo)
    val dismissed = stringResource(R.string.openitems_dismissed)
    val undo = stringResource(R.string.openitems_undo)
    val sent = stringResource(R.string.openitems_answer_sent)
    QuestionCard(
        item = item,
        draftState = OpenItemDraftState.of(item, state::lineOf),
        busy = item.id in state.busy,
        answerable = item.answerable,
        showId = showId,
        actions =
            CardActions(
                onChoose = { store.choose(item, it) },
                onSend = { words ->
                    graph.sendAnswers(connection, listOf(if (words == null) item else item.copy(pick = words)))
                    graph.notices.show(sent)
                },
                onOwnWords = { store.pick(item, it) },
                onClose = { closing ->
                    graph.appScope.launch {
                        if (store.close(item, closing).await()) {
                            val text = if (closing == OpenItemsStore.Closing.Todo) madeTodo else dismissed
                            graph.notices.show(text, undo) { store.reopen(item) }
                        }
                    }
                },
                onUndo = { store.reopen(item) },
                onMove = if (TransferCandidates.canMove(item)) ({ moving = true }) else null,
            ),
        modifier = modifier,
    )
    if (moving) TransferSheet(graph, connection, item, onDismiss = { moving = false })
}

private val CARD = RoundedCornerShape(22.dp)

/** The frame of every card that asks something. */
@Composable
internal fun AskCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = PaiColors.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(CARD)
            .background(colors.card)
            .border(1.5.dp, colors.accentContainer, CARD)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/**
 * A question of the agent, or a suggestion, the same card wherever it is answered. Tapping an answer only marks it;
 * the button under the list sends it. A single answer is that button itself. Where no session takes the message the mark stays on the server, and Add to
 * message writes it into the next one. [showId] adds the label ("D1"), which only the Open items tab wants.
 */
@Composable
fun QuestionCard(
    item: OpenItem,
    draftState: OpenItemDraftState,
    busy: Boolean,
    answerable: Boolean,
    actions: CardActions,
    modifier: Modifier = Modifier,
    showId: Boolean = false,
) {
    if (item.state != OpenItemState.Open) {
        ClosedCard(item, actions.onUndo, modifier)
        return
    }
    var later by rememberSaveable(item.id) { mutableStateOf(false) }
    val suggestion = item.kind == OpenItemKind.Act
    if (later) {
        AskCard(modifier.testTag(OpenItemTags.collapsed(item))) {
            PaiRow(
                title =
                    stringResource(
                        if (suggestion) R.string.openitems_later_suggestion else R.string.openitems_later_question,
                    ),
                opens = RowOpens.Here(false),
                padding =
                    androidx.compose.foundation.layout
                        .PaddingValues(0.dp),
                onClick = { later = false },
            )
        }
        return
    }
    AskCard(modifier.testTag(OpenItemTags.card(item))) {
        Head(item, showId)
        AskTitle(item.title)
        if (item.context.isNotBlank()) {
            CompositionLocalProvider(LocalContentColor provides PaiColors.current.on2) { MarkdownText(item.context) }
        }
        // One answer to give needs no marking first: it is the button.
        val only = item.options.singleOrNull()?.takeIf { answerable && item.ownWords == null }
        item.options.filter { it != only }.forEach { option ->
            Answer(
                text = option,
                selected = item.isPicked(option),
                recommended = !suggestion && item.isRecommended(option),
                enabled = !busy,
                modifier = Modifier.testTag(OpenItemTags.option(item, option)),
            ) { actions.onChoose(option) }
        }
        item.ownWords?.let { own ->
            Answer(own, selected = true, recommended = false, enabled = false) {}
        }
        Status(item, draftState, answerable)
        if (only != null) {
            PaiButton(
                only,
                { actions.onSend(only) },
                Modifier.fillMaxWidth().testTag(OpenItemTags.option(item, only)),
                enabled = !busy,
            )
        } else if (item.pick != null && answerable) {
            PaiButton(
                stringResource(R.string.openitems_send_answer),
                { actions.onSend(null) },
                Modifier.fillMaxWidth().testTag(OpenItemTags.send(item)),
                enabled = !busy,
            )
        }
        Footer(item, busy, answerable, actions, onLater = { later = true })
    }
}

@Composable
private fun Head(
    item: OpenItem,
    showId: Boolean,
) = AskHead(
    stringResource(if (item.kind == OpenItemKind.Act) R.string.openitems_suggestion else R.string.openitems_question),
    waits = item.blocks,
    id = item.label.takeIf { showId },
)

/** The first line of a card that asks: what it is, and that PAI cannot go on without an answer. */
@Composable
internal fun AskHead(
    kind: String,
    waits: Boolean,
    id: String? = null,
) {
    val colors = PaiColors.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                kind.uppercase(),
                style = PaiType.over,
                color = colors.on2,
            )
            id?.let { Text(it, style = PaiType.meta, color = colors.on3) }
        }
        if (waits) {
            PaiChip(stringResource(R.string.sessions_state_blocked), icon = Sign.Question.icon, hue = PaiHue.Amber)
        }
    }
}

/** The question itself. */
@Composable
internal fun AskTitle(text: String) =
    Text(
        text,
        style = PaiType.title.written.copy(fontSize = 19.sp),
        color = PaiColors.current.on,
        modifier = Modifier.semantics { heading() },
    )

/** One answer of a card that asks: a tap marks it, nothing is sent yet. */
@Composable
internal fun Answer(
    text: String,
    selected: Boolean,
    recommended: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = PaiColors.current
    val ink = if (selected) colors.onAccentContainer else colors.on
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) colors.accentContainer else colors.field)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PaiRadio(selected)
        Column(Modifier.weight(1f)) {
            Text(text, style = PaiType.row.written, color = ink)
            if (recommended) {
                Text(
                    stringResource(R.string.openitems_recommended),
                    style = PaiType.meta,
                    color = if (selected) ink else colors.accentText,
                )
            }
        }
    }
}

/** Where the mark stands, when the card itself does not send it. */
@Composable
private fun Status(
    item: OpenItem,
    draftState: OpenItemDraftState,
    answerable: Boolean,
) {
    val text =
        when (draftState) {
            OpenItemDraftState.InMessage -> stringResource(R.string.openitems_in_message)
            is OpenItemDraftState.Changed -> stringResource(R.string.openitems_changed_since_added, draftState.line)
            OpenItemDraftState.None ->
                item.pick
                    ?.takeUnless { answerable }
                    ?.let { stringResource(R.string.openitems_picked_not_in_message, it) }
        } ?: return
    Text(text, style = PaiType.body2, color = PaiColors.current.on2)
}

/** Own answer, Not now and the rest behind the three dots; the own answer is written in a sheet over the keyboard. */
@Composable
private fun Footer(
    item: OpenItem,
    busy: Boolean,
    answerable: Boolean,
    actions: CardActions,
    onLater: () -> Unit,
) {
    var writing by rememberSaveable(item.id) { mutableStateOf(false) }
    // Held outside the sheet, so closing it by accident loses nothing.
    var words by rememberSaveable(item.id) { mutableStateOf(item.ownWords.orEmpty()) }
    var menu by rememberSaveable(item.id) { mutableStateOf(false) }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        PaiButton(
            stringResource(R.string.openitems_own_answer),
            { writing = true },
            Modifier.testTag(OpenItemTags.ownWords(item)),
            style = PaiButtonStyle.Text,
            icon = PaiIcons.edit,
            enabled = !busy,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            PaiButton(
                stringResource(R.string.openitems_not_now),
                onLater,
                Modifier.testTag(OpenItemTags.notNow(item)),
                style = PaiButtonStyle.Text,
            )
            Box {
                PaiIconButton(
                    PaiIcons.moreHoriz,
                    stringResource(R.string.openitems_more),
                    { menu = true },
                    Modifier.testTag(OpenItemTags.more(item)),
                    enabled = !busy,
                )
                PaiMenu(menu, { menu = false }) {
                    Item(
                        stringResource(R.string.openitems_todo),
                        Sign.NewTodo.icon,
                        Modifier.testTag(OpenItemTags.todo(item)),
                    ) { actions.onClose(OpenItemsStore.Closing.Todo) }
                    actions.onMove?.let { move ->
                        Item(
                            stringResource(R.string.openitems_move),
                            PaiIcons.moveItem,
                            Modifier.testTag(OpenItemTags.transfer(item)),
                            onClick = move,
                        )
                    }
                    Item(
                        stringResource(R.string.openitems_dismiss),
                        PaiIcons.close,
                        Modifier.testTag(OpenItemTags.dismiss(item)),
                    ) { actions.onClose(OpenItemsStore.Closing.Dismissed) }
                }
            }
        }
    }
    if (writing) {
        OwnWordsSheet(
            item = item,
            text = words,
            onText = { words = it },
            answerable = answerable,
            onDone = {
                writing = false
                if (answerable && words.isNotBlank()) actions.onSend(words.trim()) else actions.onOwnWords(words)
            },
            onRemove = {
                writing = false
                words = ""
                actions.onOwnWords(null)
            },
            onDismiss = { writing = false },
        )
    }
}

@Composable
internal fun OwnWordsSheet(
    item: OpenItem,
    text: String,
    onText: (String) -> Unit,
    answerable: Boolean,
    onDone: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.openitems_own_words_title),
        subtitle = item.title,
        subtitleStyle = PaiType.body2.written,
        footer = {
            PaiButton(
                stringResource(
                    if (answerable) R.string.openitems_send_answer else R.string.openitems_own_words_save,
                ),
                onDone,
                Modifier.fillMaxWidth().testTag(OpenItemTags.OWN_WORDS_SAVE),
                enabled = text.isNotBlank(),
            )
            if (item.ownWords != null) {
                PaiButton(
                    stringResource(R.string.openitems_own_words_remove),
                    onRemove,
                    Modifier.fillMaxWidth().testTag(OpenItemTags.OWN_WORDS_REMOVE),
                    style = PaiButtonStyle.Text,
                )
            }
        },
    ) {
        PaiField(
            value = text,
            onValueChange = onText,
            placeholder = stringResource(R.string.openitems_own_words_hint),
            singleLine = false,
            minHeight = 112.dp,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier =
                Modifier
                    .padding(horizontal = 16.dp)
                    .focusWhenShown()
                    .testTag(OpenItemTags.OWN_WORDS_FIELD),
        )
    }
}

/** An item that ended: one line saying how, with Undo where it can be taken back. */
@Composable
private fun ClosedCard(
    item: OpenItem,
    onUndo: () -> Unit,
    modifier: Modifier,
) {
    val undoable = item.state == OpenItemState.Dismissed || item.state == OpenItemState.Todo
    AskCard(modifier.testTag(OpenItemTags.card(item))) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (item.state == OpenItemState.Answered) {
                PaiIcon(PaiIcons.checkCircleFill, null, tint = PaiColors.current.green.text, size = 20.dp)
            }
            Text(
                closedPhrase(item),
                style = PaiType.body2,
                color = PaiColors.current.on2,
                modifier = Modifier.weight(1f),
            )
            if (undoable) {
                PaiButton(
                    stringResource(R.string.openitems_undo),
                    onUndo,
                    Modifier.testTag(OpenItemTags.undo(item)),
                    style = PaiButtonStyle.Text,
                )
            }
        }
    }
}

/** How a closed item ended, in a few words: "You answered: yes". */
@Composable
internal fun closedPhrase(item: OpenItem): String =
    when (item.state) {
        OpenItemState.Answered ->
            item.answer?.let { stringResource(R.string.openitems_you_answered, it) }
                ?: stringResource(R.string.openitems_answered)
        OpenItemState.Dismissed -> stringResource(R.string.openitems_dismissed)
        OpenItemState.Todo -> stringResource(R.string.openitems_made_todo)
        OpenItemState.Withdrawn -> stringResource(R.string.openitems_withdrawn)
        OpenItemState.Expired -> stringResource(R.string.openitems_expired)
        OpenItemState.Moved ->
            item.movedTo?.sessionTitle?.let { stringResource(R.string.openitems_moved_to, it) }
                ?: stringResource(R.string.openitems_moved_away)
        else -> stringResource(R.string.openitems_closed)
    }
