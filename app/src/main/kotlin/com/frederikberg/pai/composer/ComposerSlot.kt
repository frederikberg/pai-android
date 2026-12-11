package com.frederikberg.pai.composer

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection

/** What a composer writes into. */
sealed interface ComposerTarget {
    data class Session(
        val id: String,
    ) : ComposerTarget

    data object NewSession : ComposerTarget
}

/** The composer, as the session screen and a report's owner bar host it. Draws nothing. */
@Composable
fun ComposerSlot(
    graph: AppGraph,
    connection: Connection,
    target: ComposerTarget,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}
