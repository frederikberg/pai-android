package com.frederikberg.pai.transcript

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import com.frederikberg.pai.kit.openitems.ItemMarker
import com.frederikberg.pai.kit.transcript.TranscriptRow

/** An open item where a reply asks it. */
data class ShownItem(
    val messageId: Long,
    /** Null for a place that is only the message. */
    val marker: ItemMarker?,
)

/** Which open items the person can see in the conversation right now, and the way to one they cannot. */
@Stable
class ConversationItems(
    val onScreen: State<Set<ShownItem>>,
    /** Scrolls to the item, reading its part of the conversation first when that is not loaded. */
    val show: (ShownItem) -> Unit,
)

/** Null outside a conversation. */
val LocalConversationItems = staticCompositionLocalOf<ConversationItems?> { null }

/** Keeps [into] at the open items the list shows. */
@Composable
internal fun VisibleItems(
    listState: LazyListState?,
    rows: List<TranscriptRow>,
    into: MutableState<Set<ShownItem>>,
) {
    val current by rememberUpdatedState(rows)
    LaunchedEffect(listState) {
        val list = listState ?: return@LaunchedEffect
        snapshotFlow {
            val keys = list.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key }
            current
                .filterIsInstance<TranscriptRow.Question>()
                .filter { it.key in keys }
                .mapNotNullTo(
                    HashSet(),
                ) { row -> TranscriptRow.messageIdOf(row.key)?.let { ShownItem(it, row.marker) } }
        }.collect { into.value = it }
    }
}
