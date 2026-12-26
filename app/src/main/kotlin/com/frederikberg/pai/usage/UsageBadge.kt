package com.frederikberg.pai.usage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.SessionBilling
import com.frederikberg.pai.contract.Usage
import com.frederikberg.pai.contract.UsageWindow
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.kit.usage.guestView
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiPalette
import kotlin.math.roundToInt

object UsageBadgeTags {
    const val BADGE = "usage-badge"
}

/**
 * The plan's usage in a few characters, for the new-session screen: the 5-hour and 7-day windows each in the
 * colour of its own pace, and when the 5-hour one resets. A guest sees the guests' share of the week instead, with a
 * warning sign when the plan itself is nearly full. It follows what the chosen model draws on ([billing]): on the
 * Mistral plan it is a guest's Mistral share, on a model paid per use there is no plan to show. Draws nothing until
 * the server has a report.
 */
@Composable
fun UsageBadge(
    graph: AppGraph,
    connection: Connection,
    billing: SessionBilling? = null,
    modifier: Modifier = Modifier,
) {
    val store = remember(graph, connection) { graph.usageStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(store) {
        store.refresh()
        store.poll()
    }
    state.usage?.let { UsageBadgeContent(it, modifier, billing) }
}

/** The badge for a report already read. */
@Composable
fun UsageBadgeContent(
    usage: Usage,
    modifier: Modifier = Modifier,
    billing: SessionBilling? = null,
) {
    val resources = LocalContext.current.resources
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    if (billing == SessionBilling.Api) return
    if (billing == SessionBilling.MistralPlan) {
        val mistral = usage.guestMistral ?: return
        val percent = mistral.share?.percent?.roundToInt()
        val alert = mistral.planAlert.isNotEmpty()
        if (percent == null && !alert) return
        val description =
            listOfNotNull(
                percent?.let { resources.getString(R.string.usage_badge_guest_mistral, it) },
                if (alert) resources.getString(R.string.usage_badge_plan_alert) else null,
            ).joinToString(". ")
        Row(modifier.testTag(UsageBadgeTags.BADGE).clearAndSetSemantics { contentDescription = description }) {
            Text(MISTRAL_MARK, color = dim, maxLines = 1)
            percent?.let { Text(" $it%", color = paceColor(mistral.share?.level), maxLines = 1) }
            if (alert) Text(" ⚠", color = PaiPalette.red500, maxLines = 1)
        }
        return
    }
    val guest = guestView(usage)
    if (guest != null) {
        if (guest.isEmpty) return
        val description =
            listOfNotNull(
                guest.percent?.let { resources.getString(R.string.usage_badge_guest, it) },
                if (guest.showsPlanAlert) resources.getString(R.string.usage_badge_plan_alert) else null,
            ).joinToString(". ")
        Row(
            modifier.testTag(UsageBadgeTags.BADGE).clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaiIcon(Sign.GuestShare.icon, null, tint = dim, size = 14.dp)
            guest.percent?.let { Text(" $it%", color = paceColor(guest.level), maxLines = 1) }
            if (guest.showsPlanAlert) Text(" ⚠", color = PaiPalette.red500, maxLines = 1)
        }
        return
    }
    if (usage.fiveHour == null && usage.sevenDay == null) return
    val fiveLevel = usage.fiveHour?.pace?.level
    val sevenLevel = usage.sevenDay?.pace?.level
    val context = LocalContext.current
    val reset =
        usage.fiveHour
            ?.resetsAt
            ?.let(::parseIsoInstant)
            ?.let { PaiTime.clock(context, it) }
    val text =
        buildAnnotatedString {
            withStyle(SpanStyle(color = paceColor(fiveLevel))) { append(percent(usage.fiveHour)) }
            withStyle(SpanStyle(color = paceColor(sevenLevel))) { append("/" + percent(usage.sevenDay)) }
            reset?.let { withStyle(SpanStyle(color = dim)) { append(" $it") } }
        }
    val description =
        listOfNotNull(
            resources.getString(R.string.usage_badge_five_hour, percent(usage.fiveHour)),
            resources.getString(R.string.usage_badge_seven_day, percent(usage.sevenDay)),
        ).joinToString(", ")
    Row(
        modifier.testTag(UsageBadgeTags.BADGE).clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        PaiIcon(Sign.GuestShare.icon, null, tint = dim, size = 14.dp)
        Text(text, maxLines = 1, overflow = TextOverflow.Clip)
    }
}

/** Mistral's own mark where the Claude badge has the hourglass. */
private const val MISTRAL_MARK = "M"

private fun percent(window: UsageWindow?): String = window?.let { "${it.utilization.roundToInt()}%" } ?: "–"
