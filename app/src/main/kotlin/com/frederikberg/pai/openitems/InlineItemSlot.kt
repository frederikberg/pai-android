package com.frederikberg.pai.openitems

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.openitems.ItemMarker
import com.frederikberg.pai.kit.session.Connection

/** The open item a reply embeds at [marker], drawn in its place in the transcript. Draws nothing. */
@Composable
fun InlineItemSlot(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    marker: ItemMarker,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}

/** The session's open items, pinned above its transcript. Draws nothing. */
@Composable
fun SessionItemsPin(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}
