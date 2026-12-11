package com.frederikberg.pai.usage

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection

/** The plan's usage in a few characters, for the session header and the new-session screen. Draws nothing. */
@Composable
fun UsageBadge(
    graph: AppGraph,
    connection: Connection,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}
