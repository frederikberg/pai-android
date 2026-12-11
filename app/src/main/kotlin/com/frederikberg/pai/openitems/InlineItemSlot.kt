package com.frederikberg.pai.openitems

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.kit.openitems.InlineItemDisplay
import com.frederikberg.pai.kit.openitems.ItemMarker
import com.frederikberg.pai.kit.openitems.ItemWords
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.markdown.MarkdownText
import com.frederikberg.pai.ui.theme.PaiColors

object InlineItemTags {
    fun line(item: OpenItem) = "inline-item-${item.label ?: item.id}"

    const val BLOCK = "inline-item-block"
}

/**
 * The open item a reply embeds at [marker], drawn in its place in the transcript: while open the same
 * card the pin and the Open items list draw; once closed one line saying how it ended, which a tap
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
    InlineItem(
        display = display,
        modifier = modifier,
        onToggleReopened = { id -> reopened = if (id in reopened) reopened - id else reopened + id },
        openCard = { item -> OpenItemCardRoute(graph, connection, item, contextAlwaysShown = true) },
    )
}

/** One place of a reply, drawn from what it resolved to. */
@Composable
fun InlineItem(
    display: InlineItemDisplay,
    onToggleReopened: (String) -> Unit,
    openCard: @Composable (OpenItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (display) {
        InlineItemDisplay.Loading -> Unit
        is InlineItemDisplay.Marker -> Text(display.text, modifier.fillMaxWidth())
        is InlineItemDisplay.BlockText -> BlockText(display, modifier)
        is InlineItemDisplay.Open -> Column(modifier) { openCard(display.item) }
        is InlineItemDisplay.Closed ->
            ClosedLine(
                display.item,
                onClick = { onToggleReopened(display.item.id) },
                modifier,
            )
        is InlineItemDisplay.Reopened ->
            ReopenedCard(
                display.item,
                onClick = { onToggleReopened(display.item.id) },
                modifier,
            )
    }
}

@Composable
private fun BlockText(
    block: InlineItemDisplay.BlockText,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag(InlineItemTags.BLOCK),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (block.title.isNotEmpty()) Text(block.title, fontWeight = FontWeight.Bold)
            if (block.body.isNotEmpty()) MarkdownText(block.body)
        }
    }
}

@Composable
private fun ClosedLine(
    item: OpenItem,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val answered = item.state == OpenItemState.Answered
    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.openitems_inline_shows_whole), onClick = onClick)
                .testTag(InlineItemTags.line(item)),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border =
            BorderStroke(
                1.dp,
                if (answered) PaiColors.roles.dotDone else MaterialTheme.colorScheme.outlineVariant,
            ),
    ) {
        Text(
            ItemWords.closedLine(item),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}

/** A closed item opened again: its line, which closes it, then what the open card said, with nothing to press. */
@Composable
private fun ReopenedCard(
    item: OpenItem,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth().testTag(InlineItemTags.line(item)),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                ItemWords.closedLine(item),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
            )
            if (item.kind.raw == "decision" && item.recommendation.isNotEmpty()) {
                Text(
                    stringResource(R.string.openitems_inline_recommended, item.recommendation),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (item.context.isNotBlank()) MarkdownText(item.context)
            for (option in item.options) {
                val chosen = item.state == OpenItemState.Answered && item.answer == option
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border =
                        BorderStroke(
                            if (chosen) 2.dp else 1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                ) {
                    Text(
                        option,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                        color =
                            if (chosen) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                    )
                }
            }
        }
    }
}
