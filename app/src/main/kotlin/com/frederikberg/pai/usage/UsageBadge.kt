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
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.usage.Allowance
import com.frederikberg.pai.kit.usage.Budget
import com.frederikberg.pai.kit.usage.UsageState
import com.frederikberg.pai.kit.usage.allowances
import com.frederikberg.pai.kit.usage.guestView
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiPalette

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
    val context = LocalContext.current
    val resources = context.resources
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    if (billing == SessionBilling.Api) return
    val allowances = UsageState(usage).allowances()

    fun allowance(budget: Budget) = allowances.firstOrNull { it.budget == budget }

    fun spoken(
        budgets: List<Allowance>,
        alert: Boolean,
    ) = (budgets.map { usageSentence(context, it) } + listOfNotNull(
        if (alert) resources.getString(R.string.usage_badge_plan_alert) else null,
    )).joinToString(". ")

    if (billing == SessionBilling.MistralPlan) {
        val mistral = usage.guestMistral ?: return
        val share = allowance(Budget.Mistral)
        val alert = mistral.planAlert.isNotEmpty()
        if (share == null && !alert) return
        val description = spoken(listOfNotNull(share), alert)
        Row(modifier.testTag(UsageBadgeTags.BADGE).clearAndSetSemantics { contentDescription = description }) {
            Text(MISTRAL_MARK, color = dim, maxLines = 1)
            share?.let {
                Text(
                    " " + resources.getString(R.string.usage_left, it.percentLeft),
                    color = paceColor(it.level),
                    maxLines = 1,
                )
            }
            if (alert) Text(" ⚠", color = PaiPalette.red500, maxLines = 1)
        }
        return
    }
    val guest = guestView(usage)
    if (guest != null) {
        if (guest.isEmpty) return
        val share = allowance(Budget.Claude)
        val description = spoken(listOfNotNull(share), guest.showsPlanAlert)
        Row(
            modifier.testTag(UsageBadgeTags.BADGE).clearAndSetSemantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PaiIcon(Sign.GuestShare.icon, null, tint = dim, size = 14.dp)
            share?.let {
                Text(
                    " " + resources.getString(R.string.usage_left, it.percentLeft),
                    color = paceColor(it.level),
                    maxLines = 1,
                )
            }
            if (guest.showsPlanAlert) Text(" ⚠", color = PaiPalette.red500, maxLines = 1)
        }
        return
    }
    val five = allowance(Budget.FiveHours)
    val week = allowance(Budget.Week)
    if (five == null && week == null) return
    val reset = five?.resetsAt?.let { PaiTime.clock(context, it) }
    val left = { it: Allowance? -> it?.let { a -> "${a.percentLeft}%" } ?: "–" }
    val leftWords = resources.getString(R.string.usage_badge_left)
    val text =
        buildAnnotatedString {
            withStyle(SpanStyle(color = paceColor(five?.level))) { append(left(five)) }
            withStyle(SpanStyle(color = paceColor(week?.level))) { append("/" + left(week)) }
            withStyle(SpanStyle(color = dim)) { append(" $leftWords" + reset?.let { " · $it" }.orEmpty()) }
        }
    val description = spoken(listOfNotNull(five, week), false)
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
