package com.frederikberg.pai.subagents

import android.text.format.DateUtils
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.subagents.SubagentListState
import com.frederikberg.pai.kit.subagents.subagentLabel
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Tag
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

object SubagentListTags {
    const val LIST = "subagent-list"
    const val EMPTY = "subagent-list-empty"

    fun row(session: Session) = "subagent-row-${session.id}"
}

/** One conversation's subagents wired to the connection; a tap opens the subagent's transcript. */
@Composable
fun SubagentListRoute(
    graph: AppGraph,
    connection: Connection,
    parentId: String,
    nav: AppNavigator,
) {
    val store = remember(graph, connection, parentId) { graph.subagentList(connection, parentId) }
    val state by store.state.collectAsState()
    val parent by remember(graph, connection, parentId) {
        graph.sessionDirectory(connection).session(parentId)
    }.collectAsState()
    val agents = parent?.activityCounts?.agents
    LaunchedEffect(store) { store.loadInitial() }
    // The parent's agent count is kept current by the session list: a change is the cue to look again.
    LaunchedEffect(store, agents) { agents?.let { store.noteParentAgentsCount(it) } }
    SubagentListScreen(
        state = state,
        parentTitle = parent?.let { it.title ?: it.initialMessage },
        onOpen = { nav.openSession(it.id) },
        onLoadMore = { store.loadMore() },
        onBack = nav::back,
    )
}

/**
 * One conversation's own subagents, newest activity first. A row opens the agent in the ordinary
 * transcript. Older pages load before the reader reaches the end.
 */
@Composable
fun SubagentListScreen(
    state: SubagentListState,
    parentTitle: String?,
    onOpen: (Session) -> Unit,
    onLoadMore: suspend () -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(listState, state.hasMore, state.subagents.size) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo
                .lastOrNull()
                ?.index ?: 0
        }.collect { last -> if (state.hasMore && last >= state.subagents.size - LOAD_MORE_LEAD_ROWS) onLoadMore() }
    }
    PaiScaffold(
        topBar = {
            PushedBar(
                stringResource(R.string.openitems_subagents_title),
                onBack,
                subtitle = parentTitle?.let { stringResource(R.string.openitems_subagents_of, it) },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().testTag(SubagentListTags.LIST), state = listState, contentPadding = padding) {
            when {
                !state.loaded -> item(key = "loading") { LoadingText() }
                state.subagents.isEmpty() && state.error == null ->
                    item(key = "empty") {
                        EmptyState(
                            PaiIcons.neurology,
                            stringResource(R.string.openitems_subagents_empty),
                            "",
                            Modifier.testTag(SubagentListTags.EMPTY),
                        )
                    }
            }
            itemsIndexed(state.subagents, key = { _, it -> it.id }) { index, subagent ->
                SubagentRow(subagent, Modifier.hairlineAbove(index > 0), onClick = { onOpen(subagent) })
            }
            state.error?.let { error ->
                item(key = "error") {
                    Text(
                        error,
                        style = PaiType.body2,
                        color = PaiColors.current.red.text,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

private const val LOAD_MORE_LEAD_ROWS = 8

/** A subagent: its label, its description or type, and at the end when it last did anything. */
@Composable
private fun SubagentRow(
    session: Session,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val label = session.subagentLabel
    val trailing =
        listOfNotNull(
            session.subagentModel,
            session.lastActivityAt?.let(::relativeTime),
            session.sessionTokens.takeIf { it > 0 }?.let(::tokens),
        ).joinToString(" · ")
    val type = session.subagentType?.takeIf { it != label }
    val description = session.subagentDescription?.takeIf { session.subagentName != null }
    PaiRow(
        title = label ?: stringResource(R.string.openitems_subagents_unnamed),
        second = description,
        value = trailing.takeIf { it.isNotEmpty() },
        marks = type?.let { { Tag(it, PaiColors.current.hue(PaiHue.Grey)) } },
        atFirstLine = true,
        opens = RowOpens.Place,
        onClick = onClick,
        modifier = modifier.testTag(SubagentListTags.row(session)),
    )
}

private fun relativeTime(iso: String): String? =
    try {
        DateUtils
            .getRelativeTimeSpanString(
                OffsetDateTime.parse(iso).toInstant().toEpochMilli(),
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
            ).toString()
    } catch (_: DateTimeParseException) {
        null
    }

private fun tokens(count: Long): String = if (count >= 1000) "%.1fk".format(count / 1000.0) else count.toString()
