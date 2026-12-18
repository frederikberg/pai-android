package com.frederikberg.pai.openitems

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemReport
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.openitems.OpenItemPinFilter
import com.frederikberg.pai.kit.openitems.OpenItemPinRow
import com.frederikberg.pai.kit.openitems.OpenItemSummary
import com.frederikberg.pai.kit.openitems.hasLiveComposer
import com.frederikberg.pai.kit.openitems.isOpen
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.launch

object PinTags {
    const val PIN = "items-pin"
    const val TOGGLE = "items-pin-toggle"
    const val ALL_RECOMMENDED = "items-pin-all-recommended"

    fun row(item: OpenItem) = "items-pin-row-${item.label ?: item.id}"

    const val REPORT = "items-pin-report"
}

/** Whose open items a pin shows: one session's, or the slot's above the New Session composer. */
sealed interface PinOwner {
    val key: String

    data class Session(
        val id: String,
    ) : PinOwner {
        override val key: String get() = id
    }

    data object Slot : PinOwner {
        override val key: String get() = "slot"
    }
}

/**
 * A session's open items, pinned above its transcript. Folded to one row by default ("12 open · 3
 * decisions · 9 suggestions · 2 picked · 1 blocking", Add to message and Show); open, it lists at most
 * half the screen, scrolling: free items first, then one sub-head per report, one line per item,
 * and a tap unfolds its card in place, one at a time. Above ten items a filter row appears. Open or
 * folded is kept per owner on this device. Draws nothing while nothing is open.
 */
@Composable
fun SessionItemsPin(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    modifier: Modifier = Modifier,
) = ItemsPin(graph, connection, PinOwner.Session(sessionId), modifier)

/** The slot's open items, above the New Session composer, which the next new session takes over. */
@Composable
fun SlotItemsPin(
    graph: AppGraph,
    connection: Connection,
    modifier: Modifier = Modifier,
) = ItemsPin(graph, connection, PinOwner.Slot, modifier)

@Composable
private fun ItemsPin(
    graph: AppGraph,
    connection: Connection,
    owner: PinOwner,
    modifier: Modifier,
) {
    val store = remember(graph, connection) { graph.openItems(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(store) { store.refresh() }
    val items =
        when (owner) {
            is PinOwner.Session -> state.itemsOfSession(owner.id)
            PinOwner.Slot -> state.slotItems
        }
    val prefs = remember(graph) { graph.prefs("openitems") }
    val resources = LocalResources.current
    var isOpen by remember(owner.key) { mutableStateOf(prefs.getBoolean("pin_open_${owner.key}", false)) }
    var filter by rememberSaveable(owner.key) { mutableStateOf(OpenItemPinFilter.All) }
    var expandedId by rememberSaveable(owner.key) { mutableStateOf<String?>(null) }
    // The lines go to the owner the items carry, or to the slot.
    val target =
        items.firstOrNull()?.owner
            ?: OpenItemOwner(
                kind = if (owner is PinOwner.Slot) OpenItemOwnerKind.New else OpenItemOwnerKind.Session,
                sessionId = (owner as? PinOwner.Session)?.id,
            )

    ItemsPinView(
        items = items,
        addToMessage = AddToMessage.of(items, state::lineOf, canWrite = target.hasLiveComposer),
        isOpen = isOpen,
        onToggle = {
            isOpen = !isOpen
            prefs.edit().putBoolean("pin_open_${owner.key}", isOpen).apply()
        },
        onAdd = { store.addToMessage(items) },
        filter = filter,
        onFilter = { filter = it },
        expandedId = expandedId,
        onExpand = { expandedId = if (expandedId == it) null else it },
        onAllRecommended = {
            val picks = store.pickAllRecommended(items)
            graph.appScope.launch {
                val refused = picks.await()
                if (refused > 0) {
                    graph.notices.show(
                        resources.getQuantityString(R.plurals.openitems_pin_all_recommended_refused, refused, refused),
                    )
                }
            }
        },
        onOpenReport = { graph.deepLinks.post(DeepLink.Reports(it.id)) },
        card = { OpenItemCardRoute(graph, connection, it) },
        modifier = modifier,
    )
}

/** The pin drawn from what it is given; folded to one row, or open as a list. */
@Composable
fun ItemsPinView(
    items: List<OpenItem>,
    addToMessage: AddToMessage,
    isOpen: Boolean,
    onToggle: () -> Unit,
    onAdd: () -> Unit,
    filter: OpenItemPinFilter,
    onFilter: (OpenItemPinFilter) -> Unit,
    expandedId: String?,
    onExpand: (String) -> Unit,
    onAllRecommended: () -> Unit,
    onOpenReport: (OpenItemReport) -> Unit,
    card: @Composable (OpenItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val summary = OpenItemSummary.of(items)
    if (summary.open == 0) return
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag(PinTags.PIN),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onToggle).testTag(PinTags.TOGGLE),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(headline(summary), fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(if (isOpen) R.string.openitems_pin_hide else R.string.openitems_pin_show),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                AddToMessageButton(phase = addToMessage, onClick = onAdd)
            }
            if (isOpen) {
                HorizontalDivider()
                PinList(items, summary, filter, onFilter, expandedId, onExpand, onAllRecommended, onOpenReport, card)
            }
        }
    }
}

@Composable
private fun headline(summary: OpenItemSummary): String {
    val parts = mutableListOf(stringResource(R.string.openitems_pin_headline_open, summary.open))
    if (summary.decisions >
        0
    ) {
        parts += pluralStringResource(R.plurals.openitems_pin_decisions, summary.decisions, summary.decisions)
    }
    if (summary.suggestions >
        0
    ) {
        parts += pluralStringResource(R.plurals.openitems_pin_suggestions, summary.suggestions, summary.suggestions)
    }
    if (summary.picked > 0) parts += stringResource(R.string.openitems_pin_n_picked, summary.picked)
    if (summary.blocking > 0) parts += stringResource(R.string.openitems_pin_n_blocks, summary.blocking)
    return parts.joinToString(" · ")
}

@Composable
private fun PinList(
    items: List<OpenItem>,
    summary: OpenItemSummary,
    filter: OpenItemPinFilter,
    onFilter: (OpenItemPinFilter) -> Unit,
    expandedId: String?,
    onExpand: (String) -> Unit,
    onAllRecommended: () -> Unit,
    onOpenReport: (OpenItemReport) -> Unit,
    card: @Composable (OpenItem) -> Unit,
) {
    val rows = OpenItemPinRow.rows(items, filter, keeping = expandedId)
    val half = (LocalConfiguration.current.screenHeightDp / 2).dp
    LazyColumn(Modifier.heightIn(max = half)) {
        if (summary.open > OpenItemPinFilter.ROW_THRESHOLD) {
            item(key = "filter") { FilterRow(filter, onFilter) }
        }
        if (items.any { it.kind == OpenItemKind.Decision && it.isOpenForPick }) {
            item(key = "all-recommended") {
                TextButton(onClick = onAllRecommended, modifier = Modifier.testTag(PinTags.ALL_RECOMMENDED)) {
                    Text(stringResource(R.string.openitems_pin_all_recommended))
                }
            }
        }
        items(rows, key = { it.key }) { row ->
            when (row) {
                is OpenItemPinRow.ReportHead -> ReportHead(row.report) { onOpenReport(row.report) }
                is OpenItemPinRow.Item -> ItemRow(row.item, expandedId == row.item.id, { onExpand(row.item.id) }, card)
            }
            HorizontalDivider()
        }
    }
}

private val OpenItem.isOpenForPick: Boolean get() = pick == null && isOpen

@Composable
private fun FilterRow(
    filter: OpenItemPinFilter,
    onFilter: (OpenItemPinFilter) -> Unit,
) {
    val filters = OpenItemPinFilter.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        filters.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == filter,
                onClick = { onFilter(option) },
                shape = SegmentedButtonDefaults.itemShape(index, filters.size),
            ) {
                Text(
                    stringResource(
                        when (option) {
                            OpenItemPinFilter.All -> R.string.openitems_pin_filter_all
                            OpenItemPinFilter.Decisions -> R.string.openitems_pin_filter_decisions
                            OpenItemPinFilter.Suggestions -> R.string.openitems_pin_filter_suggestions
                            OpenItemPinFilter.Picked -> R.string.openitems_pin_filter_picked
                        },
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ReportHead(
    report: OpenItemReport,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(
                onClick = onClick,
            ).padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(PinTags.REPORT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            report.title,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ItemRow(
    item: OpenItem,
    expanded: Boolean,
    onClick: () -> Unit,
    card: @Composable (OpenItem) -> Unit,
) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 8.dp)
                .testTag(PinTags.row(item)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(item.label.orEmpty(), fontWeight = FontWeight.Bold)
            Text(
                item.title,
                maxLines = if (expanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (item.blocks) Chip(stringResource(R.string.openitems_blocks), PaiColors.roles.error)
            if (item.pick != null) Chip(stringResource(R.string.openitems_picked), PaiColors.roles.warn)
        }
        if (expanded) card(item)
    }
}
