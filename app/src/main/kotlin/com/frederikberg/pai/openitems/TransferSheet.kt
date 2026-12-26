package com.frederikberg.pai.openitems

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.goesAlong
import com.frederikberg.pai.composer.sayTakenOff
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.kit.composer.Thing
import com.frederikberg.pai.kit.openitems.TransferCandidate
import com.frederikberg.pai.kit.openitems.TransferCandidates
import com.frederikberg.pai.kit.openitems.TransferTarget
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.sessions.sessionList
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.launch

object TransferTags {
    const val SHEET = "transfer-sheet"
    const val SEARCH = "transfer-search"
    const val NEW_SESSION = "transfer-new-session"
    const val NOBODY = "transfer-nobody"

    fun session(id: String) = "transfer-session-$id"
}

/**
 * Where an item moves: New session first, then the namespace's sessions, most recently active first. One tap
 * moves it and says so with an Undo, so nothing asks first. One that waits for the next new session leaves its
 * message by the same move, answer lines included.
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
    val newName = stringResource(R.string.openitems_new_session)
    val back = TransferTarget.returningTo(item.owner)
    val move = { target: TransferTarget, name: String ->
        onDismiss()
        graph.appScope.launch {
            val along = graph.goesAlong(connection)
            if (item.owner.kind == OpenItemOwnerKind.New) {
                graph.sayTakenOff(along.takeOff(listOf(Thing(item.id, isReport = false)), target).await())
            } else if (store.transfer(item, target)) {
                if (target == TransferTarget.NewSession) along.carryFolder(item.owner.sessionId)
                val putBack: (() -> Unit)? =
                    back?.let { origin -> { graph.appScope.launch { store.transfer(item, origin) } } }
                graph.notices.show(movedTo.format(name), undo.takeIf { putBack != null }, putBack)
            } else {
                graph.notices.show(store.state.value.error ?: failed)
            }
        }
        Unit
    }
    SessionPickSheet(
        candidates = TransferCandidates.list(rows.rows, excluding = item.owner.sessionId, query = query),
        query = query,
        onQuery = { query = it },
        onNewSession =
            if (item.owner.kind != OpenItemOwnerKind.New) ({ move(TransferTarget.NewSession, newName) }) else null,
        onNobody = null,
        onSession = { move(TransferTarget.ToSession(it.id), it.title) },
        onDismiss = onDismiss,
    )
}

/** The sheet itself, drawn from what it is given: a search field over the sessions something can move to. */
@Composable
fun SessionPickSheet(
    candidates: List<TransferCandidate>,
    query: String,
    onQuery: (String) -> Unit,
    onNewSession: (() -> Unit)?,
    onNobody: (() -> Unit)?,
    onSession: (TransferCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(
        onDismiss = onDismiss,
        modifier = Modifier.testTag(TransferTags.SHEET),
        title = stringResource(R.string.openitems_move),
        scrolls = false,
    ) {
        PaiField(
            value = query,
            onValueChange = onQuery,
            placeholder = stringResource(R.string.openitems_transfer_search),
            leadingIcon = PaiIcons.search,
            modifier = Modifier.padding(horizontal = 16.dp).testTag(TransferTags.SEARCH),
        )
        LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false).padding(top = 8.dp)) {
            if (onNewSession != null) {
                item(key = "~new") {
                    PaiRow(
                        title = stringResource(R.string.openitems_new_session),
                        leading = { PaiIcon(Sign.Session.icon, null) },
                        modifier = Modifier.testTag(TransferTags.NEW_SESSION),
                        onClick = onNewSession,
                    )
                }
            }
            if (onNobody != null) {
                item(key = "~none") {
                    PaiRow(
                        title = stringResource(R.string.openitems_transfer_nobody),
                        leading = { PaiIcon(PaiIcons.close, null) },
                        modifier = Modifier.testTag(TransferTags.NOBODY),
                        onClick = onNobody,
                    )
                }
            }
            items(candidates, key = { it.id }) { candidate ->
                val state =
                    listOfNotNull(
                        stringResource(R.string.openitems_scheduled).takeIf { candidate.isScheduled },
                        stringResource(
                            if (candidate.isLive) {
                                R.string.openitems_transfer_live
                            } else {
                                R.string.openitems_transfer_closed
                            },
                        ),
                    ).joinToString(" · ")
                PaiRow(
                    title = candidate.title,
                    titleStyle = PaiType.row.written,
                    second = state,
                    leading = { PaiIcon(Sign.Session.icon, null) },
                    modifier = Modifier.testTag(TransferTags.session(candidate.id)),
                    onClick = { onSession(candidate) },
                )
            }
        }
    }
}
