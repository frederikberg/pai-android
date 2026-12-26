package com.frederikberg.pai.openitems

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.openitems.ItemMarker
import com.frederikberg.pai.kit.openitems.hasLiveComposer
import com.frederikberg.pai.kit.openitems.isOpen
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.transcript.LocalConversationItems
import com.frederikberg.pai.transcript.ShownItem
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

object PinTags {
    const val PIN = "items-pin"
    const val TOGGLE = "items-pin-toggle"
    const val SEND = "items-pin-send"
}

/**
 * The one line under a conversation's bar while something waits for the person and none of it is on screen. A tap
 * goes to the first item in the conversation, or shows the cards in a sheet where it has no place there. Several
 * marked answers can be sent from the line at once.
 */
@Composable
fun SessionItemsPin(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    modifier: Modifier = Modifier,
) {
    val store = remember(graph, connection) { graph.openItems(connection) }
    val state by store.state.collectAsState()
    ItemsStrip(graph, connection, state.itemsOfSession(sessionId), conversationPlaces(), modifier)
}

/** The same line above the New Session composer, for what the next session takes over. */
@Composable
fun SlotItemsPin(
    graph: AppGraph,
    connection: Connection,
    modifier: Modifier = Modifier,
) {
    val store = remember(graph, connection) { graph.openItems(connection) }
    val state by store.state.collectAsState()
    ItemsStrip(graph, connection, state.slotItems, Places.none, modifier)
}

/** The places of the conversation this line stands in. */
@Composable
private fun conversationPlaces(): Places {
    val conversation = LocalConversationItems.current ?: return Places.none
    val onScreen by conversation.onScreen
    return Places(
        inSight = { item -> onScreen.any(item::isAt) },
        show = { item ->
            val messageId = item.messageId
            if (messageId != null) conversation.show(ShownItem(messageId, item.marker))
            messageId != null
        },
    )
}

private fun OpenItem.isAt(shown: ShownItem): Boolean =
    when (val marker = shown.marker) {
        is ItemMarker.Decision -> kind == OpenItemKind.Decision && number == marker.number
        is ItemMarker.Suggestion -> kind == OpenItemKind.Act && number == marker.number
        is ItemMarker.Block -> messageId == shown.messageId && messagePosition == marker.position
        null -> messageId == shown.messageId
    }

/** The marker a reply places the item by; null for one written as a block, which is found by its message. */
private val OpenItem.marker: ItemMarker?
    get() =
        number?.takeIf { messagePosition == null }?.let {
            if (kind == OpenItemKind.Act) ItemMarker.Suggestion(it) else ItemMarker.Decision(it)
        }

/** Where the items stand in what is on screen: whether one is in sight, and the way to one that is not. */
internal class Places(
    val inSight: (OpenItem) -> Boolean,
    /** Goes to the item; false when the screen has no place for it. */
    val show: (OpenItem) -> Boolean,
) {
    companion object {
        val none = Places(inSight = { false }, show = { false })
    }
}

@Composable
internal fun ItemsStrip(
    graph: AppGraph,
    connection: Connection,
    items: List<OpenItem>,
    places: Places,
    modifier: Modifier = Modifier,
) {
    val store = remember(graph, connection) { graph.openItems(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(store) { store.refresh() }
    var listed by rememberSaveable { mutableStateOf(false) }
    val open = items.filter { it.isOpen }
    if (open.isEmpty() || open.any(places.inSight)) return
    val ready = AddToMessage.picked(open).filter { it.answerable }
    val add =
        AddToMessage.of(
            open,
            state::lineOf,
            canWrite = open.first().owner.hasLiveComposer && ready.isEmpty(),
        )
    val sent = stringResource(R.string.openitems_answer_sent)
    StripLine(
        items = open,
        ready = ready.size,
        add = add,
        onOpen = { if (!places.show(open.first())) listed = true },
        onSend = {
            graph.sendAnswers(connection, ready)
            graph.notices.show(sent)
        },
        onAdd = { store.addToMessage(open) },
        modifier = modifier,
    )
    if (listed) {
        PaiSheet(onDismiss = { listed = false }, title = stringResource(R.string.openitems_sheet_title)) {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                open.forEach { OpenItemCardRoute(graph, connection, it) }
            }
        }
    }
}

/** The line itself. It never wraps into two buttons and never shows a greyed one. */
@Composable
internal fun StripLine(
    items: List<OpenItem>,
    ready: Int,
    add: AddToMessage,
    onOpen: () -> Unit,
    onSend: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val questions = items.count { it.kind == OpenItemKind.Decision }
    val words =
        when {
            ready > 0 -> pluralStringResource(R.plurals.openitems_strip_ready, ready, ready)
            questions > 0 -> pluralStringResource(R.plurals.openitems_strip_questions, questions, questions)
            else -> pluralStringResource(R.plurals.openitems_strip_suggestions, items.size, items.size)
        }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(PaiShapes.field)
            .background(PaiColors.current.field)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 40.dp)
            .padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
            .testTag(PinTags.PIN),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PaiIcon(Sign.Question.filled, null, tint = PaiColors.current.amber.text, size = 20.dp)
        Text(words, style = PaiType.label, color = PaiColors.current.on, modifier = Modifier.weight(1f))
        when {
            ready > 0 -> PaiButton(stringResource(R.string.openitems_send), onSend, Modifier.testTag(PinTags.SEND))
            add.isEnabled -> AddToMessageButton(add, onAdd)
            else -> PaiIcon(PaiIcons.expandMore, null, tint = PaiColors.current.on3, size = 22.dp)
        }
    }
}
