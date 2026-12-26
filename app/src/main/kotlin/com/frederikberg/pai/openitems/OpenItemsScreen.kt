package com.frederikberg.pai.openitems

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.kit.openitems.OpenItemGroup
import com.frederikberg.pai.kit.openitems.OpenItemsState
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch

object OpenItemsTags {
    const val SCREEN = "open-items-screen"
    const val EMPTY = "open-items-empty"

    fun group(group: OpenItemGroup) = "open-items-group-${group.key}"
}

/** Where a group's label leads. */
class OpenItemLinks(
    val onOpenReport: (String) -> Unit,
    val onOpenSession: (String) -> Unit,
    val onNewSession: () -> Unit,
)

/** The Open items tab wired to the connection; [header] is what stands above the list, as its first item. */
@Composable
fun OpenItemsTab(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    padding: PaddingValues,
    header: @Composable () -> Unit,
) {
    val store = remember(graph, connection) { graph.openItems(connection) }
    val state by store.state.collectAsState()
    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { store.refresh() }
    // A closed item's Undo is only worth showing where it stood: leaving drops it from the list.
    DisposableEffect(store) { onDispose { store.clearClosed() } }
    OpenItemsList(
        state = state,
        refreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                store.refresh()
                refreshing = false
            }
        },
        links =
            OpenItemLinks(
                onOpenReport = { nav.open(Route.Report(it)) },
                onOpenSession = { nav.openSession(it) },
                onNewSession = { nav.open(Route.NewSession()) },
            ),
        card = { item -> OpenItemCardRoute(graph, connection, item, showId = true) },
        padding = padding,
        header = header,
    )
}

/**
 * Everything that waits on the reader or is offered to them, across reports and sessions, grouped by where it
 * comes from, groups with a question first. A group's label leads there.
 */
@Composable
fun OpenItemsList(
    state: OpenItemsState,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    links: OpenItemLinks,
    card: @Composable (OpenItem) -> Unit,
    padding: PaddingValues = PaddingValues(),
    header: @Composable () -> Unit = {},
) {
    val groups = OpenItemGroup.of(state.items)
    PaiRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.testTag(OpenItemsTags.SCREEN),
    ) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item(key = "~header") { header() }
            when {
                !state.loaded && groups.isEmpty() ->
                    item(key = "~loading") { LoadingText() }
                groups.isEmpty() ->
                    item(key = "~empty") {
                        EmptyState(
                            PaiIcons.checkCircle,
                            stringResource(R.string.openitems_empty_title),
                            stringResource(R.string.openitems_nothing_waiting),
                            Modifier.testTag(OpenItemsTags.EMPTY),
                        )
                    }
                else ->
                    groups.forEach { group ->
                        item(key = "~head-${group.key}") { GroupLabel(group, links) }
                        group.items.forEach { item ->
                            item(key = item.id) { CardPlace { card(item) } }
                        }
                    }
            }
            (state.error ?: state.loadError)?.let { problem ->
                item(key = "~error") {
                    Text(
                        problem,
                        style = PaiType.body2,
                        color = PaiColors.current.red.text,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CardPlace(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) { content() }
}

@Composable
private fun GroupLabel(
    group: OpenItemGroup,
    links: OpenItemLinks,
) {
    val reportId = group.reportId
    val sessionId = group.owner.sessionId
    val onClick: (() -> Unit)? =
        when {
            reportId != null -> ({ links.onOpenReport(reportId) })
            sessionId != null -> ({ links.onOpenSession(sessionId) })
            group.owner.kind == OpenItemOwnerKind.New -> links.onNewSession
            else -> null
        }
    val title =
        when (group.kind) {
            OpenItemGroup.Kind.Slot -> stringResource(R.string.openitems_group_slot)
            else -> group.title ?: stringResource(R.string.openitems_group_session_untitled)
        }
    SectionLabel(
        title,
        Modifier
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .testTag(OpenItemsTags.group(group)),
        trailing = onClick?.let { { PaiIcon(PaiIcons.chevronRight, null, tint = PaiColors.current.on3) } },
    )
}
