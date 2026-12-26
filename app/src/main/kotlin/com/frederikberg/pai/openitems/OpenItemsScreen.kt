package com.frederikberg.pai.openitems

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.kit.openitems.OpenItemGroup
import com.frederikberg.pai.kit.openitems.OpenItemSections
import com.frederikberg.pai.kit.openitems.OpenItemSummary
import com.frederikberg.pai.kit.openitems.OpenItemsState
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.launch

object OpenItemsTags {
    const val SCREEN = "open-items-screen"
    const val EMPTY = "open-items-empty"
    const val DISMISS_ALL_CONFIRM = "open-items-dismiss-all-confirm"

    fun group(group: OpenItemGroup) = "open-items-group-${group.key}"

    fun dismissAll(group: OpenItemGroup) = "open-items-dismiss-all-${group.key}"
}

/** The Open items list wired to the connection. */
@Composable
fun OpenItemsRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    val store = remember(graph, connection) { graph.openItems(connection) }
    val state by store.state.collectAsState()
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { store.refresh() }
    // A closed item's Undo is only worth showing where it stood: leaving drops it from the list.
    DisposableEffect(store) { onDispose { store.clearClosed() } }
    OpenItemsScreen(
        state = state,
        refreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                store.refresh()
                refreshing = false
            }
        },
        onDismissAll = { store.dismissAll(it.items) },
        onOpenReport = { nav.open(Route.Report(it)) },
        onOpenSession = { nav.openSession(it) },
        onNewSession = { nav.open(Route.NewSession()) },
        onBack = nav::back,
        card = { item -> OpenItemCardRoute(graph, connection, item) },
    )
}

/**
 * Open items: everything that waits on the reader or is offered to them, across reports and sessions.
 * "Needs you" holds the decisions and "You could" the suggestions; in each, groups newest first and
 * never folded: a report group for a report's items, a session group for a session's free items, the
 * new session's for the slot's. There is no composer here: picks are sent from the report or the
 * session.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenItemsScreen(
    state: OpenItemsState,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onDismissAll: (OpenItemGroup) -> Unit,
    onOpenReport: (String) -> Unit,
    onOpenSession: (String) -> Unit,
    onNewSession: () -> Unit,
    onBack: () -> Unit,
    card: @Composable (OpenItem) -> Unit,
) {
    var dismissing by remember { mutableStateOf<OpenItemGroup?>(null) }
    val sections = OpenItemSections.of(state.items)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.openitems_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = { AppHeaderActions() },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize().padding(padding).testTag(OpenItemsTags.SCREEN),
        ) {
            if (!state.loaded && sections.isEmpty) {
                Message(stringResource(R.string.openitems_loading))
            } else if (sections.isEmpty) {
                Message(stringResource(R.string.openitems_nothing_waiting), OpenItemsTags.EMPTY)
            } else {
                val summary = OpenItemSummary.of(state.items)
                val actions = GroupActions(onOpenReport, onOpenSession, onNewSession, { dismissing = it }, card)
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    section(R.string.openitems_needs_you, summary.decisions, sections.needsYou, "needs", actions)
                    section(R.string.openitems_you_could, summary.suggestions, sections.youCould, "could", actions)
                    footer(state)
                }
            }
        }
    }
    dismissing?.let { group ->
        AlertDialog(
            onDismissRequest = { dismissing = null },
            title = { Text(stringResource(R.string.openitems_dismiss_all_title)) },
            text = { Text(group.title ?: stringResource(R.string.openitems_group_slot)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dismissing = null
                        onDismissAll(group)
                    },
                    modifier = Modifier.testTag(OpenItemsTags.DISMISS_ALL_CONFIRM),
                ) { Text(stringResource(R.string.openitems_dismiss_all_confirm, group.items.size)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { dismissing = null },
                ) { Text(stringResource(R.string.openitems_own_words_cancel)) }
            },
        )
    }
}

@Composable
private fun Message(
    text: String,
    tag: String? = null,
) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = if (tag != null) Modifier.testTag(tag) else Modifier,
        )
    }
}

private class GroupActions(
    val onOpenReport: (String) -> Unit,
    val onOpenSession: (String) -> Unit,
    val onNewSession: () -> Unit,
    val onDismissAll: (OpenItemGroup) -> Unit,
    val card: @Composable (OpenItem) -> Unit,
)

private fun LazyListScope.section(
    title: Int,
    count: Int,
    groups: List<OpenItemGroup>,
    prefix: String,
    actions: GroupActions,
) {
    if (groups.isEmpty()) return
    item(key = "head-$prefix") {
        Text(
            stringResource(title, count),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    items(groups, key = { "$prefix-${it.key}" }) { group -> GroupCard(group, actions) }
}

private fun LazyListScope.footer(state: OpenItemsState) {
    val picked = OpenItemSummary.of(state.items).picked
    val problem = state.error ?: state.loadError
    if (picked > 0 || problem != null) {
        item(key = "footer") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (picked > 0) {
                    Text(
                        stringResource(R.string.openitems_picked_footer, picked),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                problem?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = PaiColors.roles.error) }
            }
        }
    }
}

@Composable
private fun GroupCard(
    group: OpenItemGroup,
    actions: GroupActions,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().testTag(OpenItemsTags.group(group)),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        headTitle(group),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    if (group.blocks) Chip(stringResource(R.string.openitems_blocks), PaiColors.roles.error)
                }
                Text(
                    subtitle(group),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    group.reportId?.let { id ->
                        TextButton(
                            onClick = { actions.onOpenReport(id) },
                        ) { Text(stringResource(R.string.openitems_open_report)) }
                    }
                    val sessionId = group.owner.sessionId
                    if (sessionId != null) {
                        TextButton(
                            onClick = { actions.onOpenSession(sessionId) },
                        ) { Text(stringResource(R.string.openitems_open_session)) }
                    } else if (group.owner.kind == OpenItemOwnerKind.New) {
                        TextButton(
                            onClick = actions.onNewSession,
                        ) { Text(stringResource(R.string.openitems_new_session)) }
                    }
                    Box(Modifier.weight(1f))
                    if (group.items.any { it.kind == OpenItemKind.Act }) {
                        TextButton(
                            onClick = { actions.onDismissAll(group) },
                            modifier = Modifier.testTag(OpenItemsTags.dismissAll(group)),
                        ) {
                            Text(
                                stringResource(R.string.openitems_dismiss_all),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            group.items.forEach { item -> key(item.id) { actions.card(item) } }
        }
    }
}

@Composable
private fun headTitle(group: OpenItemGroup): String =
    when (group.kind) {
        is OpenItemGroup.Kind.Report -> stringResource(R.string.openitems_group_report, group.title.orEmpty())
        OpenItemGroup.Kind.Session ->
            stringResource(
                R.string.openitems_group_session,
                group.title ?: stringResource(R.string.openitems_group_session_untitled),
            )
        OpenItemGroup.Kind.Slot -> stringResource(R.string.openitems_group_slot)
    }

@Composable
private fun subtitle(group: OpenItemGroup): String {
    val parts = mutableListOf<String>()
    val day =
        group.date?.let {
            DateUtils
                .getRelativeTimeSpanString(
                    it.toEpochMilli(),
                    System.currentTimeMillis(),
                    DateUtils.DAY_IN_MILLIS,
                ).toString()
        }
    when (group.kind) {
        is OpenItemGroup.Kind.Report -> {
            day?.let { parts += it }
            parts += stringResource(R.string.openitems_group_owner, ownerName(group.owner))
        }
        OpenItemGroup.Kind.Session -> {
            if (group.owner.taskName != null) parts += stringResource(R.string.openitems_scheduled)
            day?.let { parts += stringResource(R.string.openitems_last_active, it) }
        }
        OpenItemGroup.Kind.Slot -> parts += stringResource(R.string.openitems_group_slot_sub)
    }
    return parts.joinToString(" · ")
}

@Composable
private fun ownerName(owner: OpenItemOwner): String =
    when (owner.kind) {
        OpenItemOwnerKind.Session ->
            owner.taskName ?: owner.sessionTitle
                ?: stringResource(R.string.openitems_owner_session)
        OpenItemOwnerKind.New -> stringResource(R.string.openitems_group_slot)
        else -> stringResource(R.string.openitems_owner_nobody)
    }
