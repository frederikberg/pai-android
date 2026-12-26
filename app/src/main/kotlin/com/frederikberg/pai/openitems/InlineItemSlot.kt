package com.frederikberg.pai.openitems

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.kit.openitems.InlineItemDisplay
import com.frederikberg.pai.kit.openitems.ItemMarker
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.markdown.MarkdownText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

object InlineItemTags {
    fun line(item: OpenItem) = "inline-item-${item.label ?: item.id}"

    const val BLOCK = "inline-item-block"
}

/**
 * The open item a reply embeds at [marker], drawn in its place in the transcript: while open the same
 * card the strip and the Open items tab draw; once closed one line saying how it ended, which a tap
 * opens to the read-only card and closes again; a number the session never had, the marker text.
 * [messageId] is the reply's id: it finds the card the server made from a decision block, which it
 * counts by reply and position.
 */
@Composable
fun InlineItemSlot(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    marker: ItemMarker,
    modifier: Modifier = Modifier,
    messageId: Long? = null,
) {
    val store = remember(graph, connection) { graph.openItems(connection) }
    LaunchedEffect(store, sessionId) { store.watch(sessionId) }
    val state by store.state.collectAsState()
    val capabilities by connection.me.capabilities.collectAsState()
    var reopened by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val display =
        InlineItemDisplay.of(
            marker = marker,
            mayDecide = capabilities.canOpenOpenItems,
            listed = state.listedOfSession(sessionId),
            messageId = messageId,
            lineOf = state::lineOf,
            reopened = reopened.toSet(),
        )
    val session by remember(graph, connection, sessionId) {
        graph.sessionDirectory(connection).session(sessionId)
    }.collectAsState()
    InlineItem(
        display = display,
        working = session?.displayState == DisplayState.Working,
        modifier = modifier,
        onToggleReopened = { id -> reopened = if (id in reopened) reopened - id else reopened + id },
        openCard = { item -> OpenItemCardRoute(graph, connection, item) },
    )
}

/** One place of a reply, drawn from what it resolved to. */
@Composable
fun InlineItem(
    display: InlineItemDisplay,
    onToggleReopened: (String) -> Unit,
    openCard: @Composable (OpenItem) -> Unit,
    modifier: Modifier = Modifier,
    /** The session goes on with something else meanwhile, so nobody is told that it stands still. */
    working: Boolean = false,
) {
    when (display) {
        InlineItemDisplay.Loading -> Unit
        is InlineItemDisplay.Marker -> Text(display.text, modifier.fillMaxWidth())
        is InlineItemDisplay.BlockText -> BlockText(display, modifier)
        is InlineItemDisplay.Open ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                openCard(display.item)
                if (display.item.blocks && !working) {
                    Text(
                        stringResource(R.string.openitems_continues),
                        style = PaiType.meta,
                        color = PaiColors.current.on3,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        is InlineItemDisplay.Closed -> Closed(display.item, false, { onToggleReopened(display.item.id) }, modifier)
        is InlineItemDisplay.Reopened -> Closed(display.item, true, { onToggleReopened(display.item.id) }, modifier)
    }
}

@Composable
private fun BlockText(
    block: InlineItemDisplay.BlockText,
    modifier: Modifier,
) {
    PaiCard(modifier.testTag(InlineItemTags.BLOCK)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (block.title.isNotEmpty()) Text(block.title, style = PaiType.row.written, color = PaiColors.current.on)
            if (block.body.isNotEmpty()) MarkdownText(block.body)
        }
    }
}

/** How an item ended, as one row; open, it adds what the card asked, with nothing to press. */
@Composable
private fun Closed(
    item: OpenItem,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val answered = item.state == OpenItemState.Answered
    PaiCard(modifier) {
        Column {
            PaiRow(
                title = item.title,
                titleStyle = PaiType.row.written,
                second = closedPhrase(item),
                leading = {
                    PaiIcon(
                        if (answered) PaiIcons.checkCircleFill else PaiIcons.close,
                        null,
                        tint = if (answered) PaiColors.current.green.text else PaiColors.current.on3,
                    )
                },
                opens = RowOpens.Here(open),
                onClick = onClick,
                modifier = Modifier.testTag(InlineItemTags.line(item)),
            )
            if (open) {
                Column(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (item.context.isNotBlank()) MarkdownText(item.context)
                    if (item.kind == OpenItemKind.Decision && item.recommendation.isNotEmpty()) {
                        Text(
                            stringResource(R.string.openitems_inline_recommended, item.recommendation),
                            style = PaiType.body2,
                            color = PaiColors.current.accentText,
                        )
                    }
                    item.options.forEach { option ->
                        PaiRow(
                            title = option,
                            titleStyle = PaiType.row.written,
                            trailing = { PaiRadio(answered && item.answer == option) },
                            padding = PaddingValues(vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
