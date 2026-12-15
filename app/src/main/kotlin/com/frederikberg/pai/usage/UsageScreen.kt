package com.frederikberg.pai.usage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.kit.usage.GuestUsageView
import com.frederikberg.pai.kit.usage.UsageRow
import com.frederikberg.pai.kit.usage.UsageState
import com.frederikberg.pai.settings.shortText
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.theme.PaiPalette
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object UsageTags {
    const val RETRY = "usage-retry"
    const val LOADING = "usage-loading"
    const val UNKNOWN = "usage-unknown"
    const val GUEST_SHARE = "usage-guest-share"
    const val PLAN_ALERT = "usage-plan-alert"

    fun row(row: UsageRow) = "usage-row-${row.window.name}-${row.model.orEmpty()}"
}

/** The Usage app wired to the connection: reads when it opens and again every half minute while it is open. */
@Composable
fun UsageRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = remember(graph, connection) { graph.usageStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(store) {
        store.load()
        store.poll()
    }
    UsageScreen(state = state, onRetry = { graph.appScope.launch { store.load() } }, onBack = onBack)
}

/** Plan usage: the 5-hour, 7-day and per-model weekly windows, each against the steady pace to its reset; a guest's own share first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsageScreen(
    state: UsageState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_usage)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = { AppHeaderActions() },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            val guest = state.guest
            when {
                state.isLoading && state.usage == null ->
                    Text(stringResource(R.string.usage_loading), modifier = Modifier.testTag(UsageTags.LOADING))
                state.error != null && state.usage == null -> {
                    Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    OutlinedButton(onClick = onRetry, modifier = Modifier.testTag(UsageTags.RETRY)) {
                        Text(stringResource(R.string.usage_retry))
                    }
                }
                else -> {
                    if (guest != null) GuestShareCard(guest)
                    if (state.rows.isEmpty()) {
                        Text(
                            stringResource(R.string.usage_unknown),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag(UsageTags.UNKNOWN),
                        )
                    } else {
                        if (guest != null) {
                            Column {
                                Text(
                                    stringResource(R.string.usage_guest_underneath_title),
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    stringResource(R.string.usage_guest_underneath_note),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        state.rows.forEach { UsageRowCard(it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuestShareCard(guest: GuestUsageView) {
    val resources = LocalContext.current.resources
    Column(Modifier.fillMaxWidth().testTag(UsageTags.GUEST_SHARE), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val share = guest.share
        if (share != null) {
            val color = paceColor(guest.level)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(stringResource(R.string.usage_guest_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${guest.percent}%",
                    style = MaterialTheme.typography.titleLarge,
                    color = color,
                )
            }
            Bar(share.percent, null, color)
            Text(stringResource(R.string.usage_guest_explanation, share.limitPercent.roundToInt()))
            Text(
                guest.forecast?.let { stringResource(R.string.usage_guest_forecast, it) }
                    ?: stringResource(R.string.usage_guest_forecast_early),
                color = color,
            )
            Text(
                stringResource(R.string.usage_guest_legend) + share.resetsAt.resetSentence(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(stringResource(R.string.usage_guest_unknown), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (guest.showsPlanAlert) {
            Text(
                stringResource(R.string.usage_guest_alert, planAlertWords(resources, guest.planAlert)),
                color = PaiPalette.red500,
                modifier = Modifier.testTag(UsageTags.PLAN_ALERT),
            )
        } else {
            Text(
                stringResource(R.string.usage_guest_alert_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun String.resetSentence(): String {
    val at = parseIsoInstant(this) ?: return ""
    return " " + stringResource(R.string.usage_resets, at.shortText()) + "."
}

@Composable
private fun UsageRowCard(row: UsageRow) {
    val resources = LocalContext.current.resources
    val label = row.label(resources)
    val pace = row.paceText(resources)
    val color = paceColor(row.level)
    val reset =
        row.resetsAt?.let { stringResource(R.string.usage_resets, it.shortText()) }
            ?: stringResource(R.string.usage_not_started)
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(UsageTags.row(row))
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(row.percentText, style = MaterialTheme.typography.titleLarge, color = color)
        }
        Bar(row.percent, row.linePercent, MaterialTheme.colorScheme.primary)
        Text(pace ?: stringResource(R.string.usage_pace_none), color = color)
        Text(reset, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The fill is the used share, the tick the steady-pace line. */
@Composable
private fun Bar(
    percent: Double,
    linePercent: Double?,
    fill: Color,
) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
            .clearAndSetSemantics {},
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth((percent.coerceIn(0.0, 100.0) / 100).toFloat()).background(fill))
        linePercent?.let {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(2.dp)
                    .offset(x = maxWidth * (it.coerceIn(0.0, 100.0) / 100).toFloat() - 1.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant),
            )
        }
    }
}
