package com.frederikberg.pai.openitems

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.kit.openitems.TransferCandidate
import com.frederikberg.pai.kit.openitems.TransferCandidates
import com.frederikberg.pai.kit.openitems.TransferTarget
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.sessions.sessionList
import kotlinx.coroutines.launch

object TransferTags {
    const val SHEET = "transfer-sheet"
    const val SEARCH = "transfer-search"
    const val NEW_SESSION = "transfer-new-session"

    fun session(id: String) = "transfer-session-$id"
}

/**
 * Where a free item moves: New session first, then the namespace's sessions, most recently active
 * first, live ones marked. One tap moves it and says so with an Undo, so nothing asks first.
 */
@Composable
fun TransferSheet(
    graph: AppGraph,
    connection: Connection,
    item: OpenItem,
    onDismiss: () -> Unit,
) {
    val store = graph.openItems(connection)
    val rows by graph.sessionList(connection).state.collectAsState()
    var query by rememberSaveable(item.id) { mutableStateOf("") }
    val movedTo = stringResource(R.string.openitems_transfer_moved)
    val undo = stringResource(R.string.openitems_undo)
    val failed = stringResource(R.string.openitems_transfer_failed)
    val back = TransferTarget.returningTo(item.owner)
    TransferSheetContent(
        title =
            item.label?.let { stringResource(R.string.openitems_transfer_title, it) }
                ?: stringResource(R.string.openitems_transfer_title_generic),
        candidates = TransferCandidates.list(rows.rows, excluding = item.owner.sessionId, query = query),
        offersNewSession = item.owner.kind != OpenItemOwnerKind.New,
        query = query,
        onQuery = { query = it },
        onMove = { target, name ->
            onDismiss()
            graph.appScope.launch {
                if (store.transfer(item, target)) {
                    val putBack: (() -> Unit)? =
                        back?.let { origin ->
                            { graph.appScope.launch { store.transfer(item, origin) } }
                        }
                    graph.notices.show(movedTo.format(name), undo.takeIf { putBack != null }, putBack)
                } else {
                    graph.notices.show(store.state.value.error ?: failed)
                }
            }
        },
        onDismiss = onDismiss,
    )
}

/** The sheet itself, drawn from what it is given. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferSheetContent(
    title: String,
    candidates: List<TransferCandidate>,
    offersNewSession: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onMove: (TransferTarget, String) -> Unit,
    onDismiss: () -> Unit,
) {
    // Half open, the list under the search field is off the screen, where making room for the keyboard lifts nothing.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag(TransferTags.SHEET),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(bottom = 16.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                placeholder = { Text(stringResource(R.string.openitems_transfer_search)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).testTag(TransferTags.SEARCH),
            )
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                if (offersNewSession) {
                    item {
                        val name = stringResource(R.string.openitems_new_session)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onMove(TransferTarget.NewSession, name) }
                                .padding(horizontal = 24.dp, vertical = 14.dp)
                                .testTag(TransferTags.NEW_SESSION),
                        ) { Text(name, style = MaterialTheme.typography.bodyLarge) }
                    }
                }
                items(candidates, key = { it.id }) { candidate ->
                    val live = stringResource(R.string.openitems_transfer_live)
                    val closed = stringResource(R.string.openitems_transfer_closed)
                    val scheduled = stringResource(R.string.openitems_scheduled)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onMove(TransferTarget.ToSession(candidate.id), candidate.title) }
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                            .testTag(TransferTags.session(candidate.id)),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(candidate.title, maxLines = 1, modifier = Modifier.weight(1f))
                        Text(
                            listOfNotNull(
                                scheduled.takeIf { candidate.isScheduled },
                                if (candidate.isLive) live else closed,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
