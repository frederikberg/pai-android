package com.frederikberg.pai.subagents

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.subagents.SubagentListState
import com.frederikberg.pai.kit.subagents.subagentLabel
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.ui.theme.PaiColors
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
@OptIn(ExperimentalMaterial3Api::class)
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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.openitems_subagents_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (parentTitle != null) {
                Text(
                    stringResource(R.string.openitems_subagents_of, parentTitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize().testTag(SubagentListTags.LIST), state = listState) {
                when {
                    !state.loaded -> item(key = "loading") { Centered(stringResource(R.string.openitems_loading)) }
                    state.subagents.isEmpty() && state.error == null ->
                        item(
                            key = "empty",
                        ) { Centered(stringResource(R.string.openitems_subagents_empty), SubagentListTags.EMPTY) }
                }
                items(state.subagents, key = { it.id }) { subagent ->
                    SubagentRow(subagent, onClick = { onOpen(subagent) })
                    HorizontalDivider()
                }
                state.error?.let { error ->
                    item(key = "error") { Centered(error, color = PaiColors.roles.error) }
                }
            }
        }
    }
}

private const val LOAD_MORE_LEAD_ROWS = 8

@Composable
private fun Centered(
    text: String,
    tag: String? = null,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier =
                if (tag !=
                    null
                ) {
                    Modifier.testTag(tag)
                } else {
                    Modifier
                },
        )
    }
}

/** A subagent: its label, the type badge when that is not the label itself, the description when a name took the label's place, and when it last did anything. */
@Composable
private fun SubagentRow(
    session: Session,
    onClick: () -> Unit,
) {
    val label = session.subagentLabel
    val trailing =
        listOfNotNull(
            session.subagentModel,
            session.lastActivityAt?.let(::relativeTime),
            session.sessionTokens.takeIf { it > 0 }?.let(::tokens),
        ).joinToString(" · ")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(
                min = 56.dp,
            ).clickable(
                onClick = onClick,
            ).padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(SubagentListTags.row(session)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    label ?: stringResource(R.string.openitems_subagents_unnamed),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val type = session.subagentType
                if (type != null && label != type) {
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text(
                            type,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            val description = session.subagentDescription
            if (description != null && session.subagentName != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing.isNotEmpty()) {
            Text(
                trailing,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
