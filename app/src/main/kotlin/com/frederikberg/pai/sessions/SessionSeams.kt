package com.frederikberg.pai.sessions

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.ReportProblemEntry

/**
 * Everything that can be done with one session, the same sheet from the list and from inside the conversation.
 * [onFind] starts the search in the conversation; from the list it opens the conversation with the search up.
 */
@Composable
fun SessionSheetHost(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    nav: AppNavigator,
    onFind: () -> Unit,
    onClose: () -> Unit,
) {
    val session by remember(sessionId) { graph.sessionDirectory(connection).session(sessionId) }.collectAsState()
    PaiSheet(onClose, title = session?.title.orEmpty()) {
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            ReportProblemEntry(sessionId = sessionId)
        }
    }
}
