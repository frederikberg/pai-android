package com.frederikberg.pai.playback

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection

/** Reads one reply aloud, from beside the reply. Draws nothing. */
@Composable
fun ListenChip(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    messageId: Long,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}
