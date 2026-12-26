package com.frederikberg.pai.usage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.GuestMistralUsage
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.composer.percentLeft
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.kit.usage.Budget
import com.frederikberg.pai.kit.usage.UsageRow
import com.frederikberg.pai.kit.usage.UsageState
import com.frederikberg.pai.kit.usage.percentLeftOf
import com.frederikberg.pai.kit.usage.tightest
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

object UsageTags {
    const val RETRY = "usage-retry"
    const val LOADING = "usage-loading"
    const val UNKNOWN = "usage-unknown"
    const val SUMMARY = "usage-summary"
    const val GUEST_SHARE = "usage-guest-share"
    const val MISTRAL_SHARE = "usage-mistral-share"
    const val MISTRAL_USED_UP = "usage-mistral-used-up"
    const val MISTRAL_ALERT = "usage-mistral-alert"
    const val PLAN_ALERT = "usage-plan-alert"
    const val CREDIT = "usage-credit"
    const val DETAILS = "usage-details"
    const val HOW = "usage-how"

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
    val capabilities by connection.me.capabilities.collectAsState()
    // The owner's answer to the credit route is another thing, and only a guest has a month of ultra-fast.
    val guest = capabilities.role != null && !capabilities.isOwner
    LaunchedEffect(store) {
        store.load()
        store.poll()
    }
    LaunchedEffect(store, guest) { if (guest) store.loadCredit() }

    var refreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var explaining by rememberSaveable { mutableStateOf(false) }
    BackHandler(explaining) { explaining = false }
    if (explaining) {
        HowUsageWorks { explaining = false }
    } else {
        UsageScreen(
            state = state,
            onRetry = { graph.appScope.launch { store.load() } },
            onBack = onBack,
            onExplain = { explaining = true },
            refreshing = refreshing,
            onRefresh = {
                scope.launch {
                    refreshing = true
                    store.refresh()
                    if (guest) store.loadCredit()
                    refreshing = false
                }
            },
        )
    }
}

/**
 * How much is left: one sentence with the bar it speaks of, and a guest's own month of ultra-fast. Every limit by itself
 * unfolds under Details, beside the page that explains them.
 */
@Composable
fun UsageScreen(
    state: UsageState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onExplain: () -> Unit = {},
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
    now: Instant = Instant.now(),
) {
    PaiScaffold(
        topBar = {
            FirstScreenBar(stringResource(R.string.app_usage), onBack = onBack) {
                AppHeaderActions(after = { MoreButton { ReportProblem() } })
            }
        },
    ) { padding ->
        PaiRefresh(refreshing, onRefresh) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val guest = state.guest
                when {
                    state.isLoading && state.usage == null -> LoadingText(Modifier.testTag(UsageTags.LOADING))
                    state.error != null && state.usage == null ->
                        EmptyState(
                            Sign.Usage.icon,
                            stringResource(R.string.usage_loading_failed_title),
                            state.error.orEmpty(),
                            Modifier.testTag(UsageTags.RETRY),
                            hue = PaiHue.Teal,
                            action = NoticeAction(stringResource(R.string.usage_retry), onRetry),
                        )
                    else -> {
                        Summary(state, now)
                        if (state.rows.isEmpty()) {
                            Text(
                                stringResource(R.string.usage_unknown),
                                style = PaiType.body2,
                                color = PaiColors.current.on2,
                                modifier = Modifier.padding(horizontal = 4.dp).testTag(UsageTags.UNKNOWN),
                            )
                        }
                        if (guest?.showsPlanAlert == true) {
                            val resources = LocalContext.current.resources
                            NoticeCard(
                                stringResource(R.string.usage_guest_alert, planAlertWords(resources, guest.planAlert)),
                                Modifier.testTag(UsageTags.PLAN_ALERT),
                                hue = PaiHue.Red,
                                icon = Sign.Warning.icon,
                            )
                        }
                        state.guestMistral?.let { mistral ->
                            if (mistral.planAlert.isNotEmpty()) {
                                val resources = LocalContext.current.resources
                                NoticeCard(
                                    stringResource(
                                        R.string.usage_guest_mistral_alert,
                                        planAlertWords(resources, mistral.planAlert),
                                    ),
                                    Modifier.testTag(UsageTags.MISTRAL_ALERT),
                                    hue = PaiHue.Red,
                                    icon = Sign.Warning.icon,
                                )
                            }
                            // A used-up share is what a guest has to see; otherwise it unfolds with the other limits.
                            if (!mistral.available) {
                                GuestMistralShare(mistral, now, Modifier.testTag(UsageTags.MISTRAL_SHARE))
                            }
                        }
                        // Where the sentence above is about the month of ultra-fast, its card would say it twice.
                        if (state.tightest()?.budget != Budget.Ultrafast) state.credit?.let { Credit(it) }
                        var details by rememberSaveable { mutableStateOf(false) }
                        PaiGroup {
                            PaiRow(
                                title = stringResource(R.string.usage_details),
                                opens = RowOpens.Here(details),
                                modifier = Modifier.testTag(UsageTags.DETAILS),
                                onClick = { details = !details },
                            )
                        }
                        if (details) Limits(state, now)
                        PaiGroup {
                            PaiRow(
                                title = stringResource(R.string.usage_how),
                                opens = RowOpens.Place,
                                modifier = Modifier.testTag(UsageTags.HOW),
                                onClick = onExplain,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Each limit by itself, the guests' share first. */
@Composable
private fun Limits(
    state: UsageState,
    now: Instant,
) {
    state.guest?.share?.let { share ->
        Limit(
            name = stringResource(R.string.usage_guest_title),
            model = null,
            percent = share.percent,
            tick = null,
            level = share.level,
            right = parseIsoInstant(share.resetsAt)?.let { resets(it, now) },
            modifier = Modifier.testTag(UsageTags.GUEST_SHARE),
        )
    }
    state.guestMistral?.takeIf { it.available }?.let { mistral ->
        GuestMistralShare(mistral, now, Modifier.testTag(UsageTags.MISTRAL_SHARE))
    }
    if (state.guest?.share != null && state.rows.isNotEmpty()) {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Text(stringResource(R.string.usage_plan_underneath), style = PaiType.row, color = PaiColors.current.on)
            Text(
                stringResource(R.string.usage_plan_underneath_note),
                style = PaiType.body2,
                color = PaiColors.current.on2,
            )
        }
    }
    state.rows.forEach { row ->
        Limit(
            name =
                stringResource(
                    when (row.window) {
                        UsageRow.Window.FiveHour -> R.string.usage_five_hour
                        UsageRow.Window.SevenDay -> R.string.usage_seven_day
                        UsageRow.Window.SevenDayModel -> R.string.usage_seven_day_model
                    },
                ),
            model = row.model,
            percent = row.percent,
            tick = row.linePercent,
            level = row.level,
            right =
                row.resetsAt?.let { resets(it, now) }
                    ?: stringResource(R.string.usage_not_started),
            modifier = Modifier.testTag(UsageTags.row(row)),
        )
    }
}

@Composable
private fun resets(
    at: Instant,
    now: Instant,
): String = stringResource(R.string.usage_resets, PaiTime.inSentence(LocalContext.current, at, now))

/** The budget with the least left, in the same sentence as everywhere, and where it is heading. */
@Composable
private fun Summary(
    state: UsageState,
    now: Instant,
) {
    val allowance = state.tightest() ?: return
    val context = LocalContext.current
    val colors = PaiColors.current
    val (hue, icon) =
        when {
            allowance.isUsedUp -> colors.red to Sign.GuestShare.icon
            allowance.isLow -> colors.amber to Sign.Warning.icon
            else -> colors.green to PaiIcons.checkCircle
        }
    val forecast = allowance.forecastPercent
    val heading =
        when {
            allowance.credit == GuestCreditState.Economy -> stringResource(R.string.usage_credit_economy)
            allowance.credit == GuestCreditState.Paused -> stringResource(R.string.usage_credit_paused)
            allowance.isUsedUp -> null
            allowance.fullAt != null ->
                stringResource(
                    R.string.usage_forecast_full,
                    PaiTime.inSentence(context, allowance.fullAt!!, now),
                )
            forecast == null -> null
            forecast <= FULL -> stringResource(R.string.usage_forecast_lasts)
            else -> stringResource(R.string.usage_forecast_over)
        }
    PaiCard(Modifier.testTag(UsageTags.SUMMARY)) {
        Column(
            Modifier.padding(20.dp).semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val words =
                @Composable {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(usageSentence(context, allowance, now), style = PaiType.title, color = colors.on)
                        heading?.let { Text(it, style = PaiType.body2, color = colors.on2) }
                    }
                }
            // Large text gets the whole width: beside the icon it breaks inside words.
            if (isLargeText()) {
                Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PaiIcon(icon, null, tint = hue.text, size = 56.dp)
                    words()
                }
            } else {
                Row(
                    Modifier.padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PaiIcon(icon, null, tint = hue.text, size = 56.dp)
                    words()
                }
            }
            val pace = if (allowance.isUsedUp) UsagePaceLevel.Over else allowance.level
            Bar(allowance.percentLeft.toDouble(), null, PaiColors.roles.paceFill(pace), null)
            allowance.resetsAt?.takeIf { !allowance.isUsedUp }?.let {
                val text =
                    if (allowance.budget == Budget.Ultrafast) {
                        val day = PaiTime.date(it.atZone(ZoneId.of("UTC")).toLocalDate())
                        stringResource(R.string.usage_credit_refills, day)
                    } else {
                        resets(it, now)
                    }
                Text(text, style = PaiType.body2, color = colors.on2)
            }
        }
    }
}

@Composable
private fun Limit(
    name: String,
    model: String?,
    percent: Double,
    tick: Double?,
    level: UsagePaceLevel?,
    right: String?,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    val left = percentLeftOf(percent)
    // The steady-pace line, mirrored like the bar: what would be left at that pace.
    val steadyLeft = tick?.let { FULL - it }
    val steady = steadyLeft?.let { stringResource(R.string.usage_bar_on_pace, it.roundToInt()) }
    PaiCard(modifier.semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column {
                Text(name, style = PaiType.row, color = colors.on)
                model?.let { Text(it, style = PaiType.meta, color = colors.on3) }
            }
            val fill = PaiColors.roles.paceFill(if (percent >= FULL) UsagePaceLevel.Over else level)
            Bar(left.toDouble(), steadyLeft, fill, steady)
            Ends(stringResource(R.string.usage_left, left), right)
        }
    }
}

/**
 * The guests' share of the Mistral week. Unlike Claude's it is a hard stop, so the card says what happens at the limit
 * and, once it is reached, until when.
 */
@Composable
private fun GuestMistralShare(
    mistral: GuestMistralUsage,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val share = mistral.share
    if (share == null && mistral.available) return
    val colors = PaiColors.current
    val resetsAt = parseIsoInstant(mistral.until) ?: parseIsoInstant(share?.resetsAt)
    PaiCard(modifier.semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.usage_guest_mistral_title), style = PaiType.row, color = colors.on)
            share?.let {
                Bar(
                    percentLeftOf(it.percent).toDouble(),
                    null,
                    PaiColors.roles.paceFill(
                        if (it.percent >=
                            FULL
                        ) {
                            UsagePaceLevel.Over
                        } else {
                            it.level
                        },
                    ),
                    null,
                )
                Ends(
                    stringResource(R.string.usage_left, percentLeftOf(it.percent)),
                    parseIsoInstant(it.resetsAt)?.let { at -> resets(at, now) },
                )
            }
            Text(stringResource(R.string.usage_guest_mistral_limit), style = PaiType.body2, color = colors.on2)
            if (!mistral.available) {
                Text(
                    resetsAt?.let {
                        stringResource(
                            R.string.usage_guest_mistral_used_up,
                            PaiTime.inSentence(LocalContext.current, it, now),
                        )
                    }
                        ?: stringResource(R.string.usage_guest_mistral_used_up_open),
                    style = PaiType.body2,
                    color = colors.red.text,
                    modifier = Modifier.testTag(UsageTags.MISTRAL_USED_UP),
                )
            }
        }
    }
}

/** Two short facts at the two ends of a line, below each other when large text leaves no room. */
@Composable
private fun Ends(
    left: String,
    right: String?,
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(left, style = PaiType.body2, color = PaiColors.current.on)
        right?.let { Text(it, style = PaiType.body2, color = PaiColors.current.on2) }
    }
}

/** How much of a guest's month of ultra-fast is left, like the limits above it; never an amount of money. */
@Composable
private fun Credit(credit: GuestCredit) {
    val share = credit.share?.takeIf { credit.enabled } ?: return
    val colors = PaiColors.current
    val refills =
        parseIsoInstant(share.resetsAt)?.let { PaiTime.date(it.atZone(ZoneId.systemDefault()).toLocalDate()) }
    val note =
        when (share.state) {
            GuestCreditState.Economy -> stringResource(R.string.usage_credit_economy)
            GuestCreditState.Paused -> stringResource(R.string.usage_credit_paused)
            else -> null
        }
    val fill =
        if (share.state == GuestCreditState.Ok) colors.accent else PaiColors.roles.paceFill(share.level)
    PaiCard(Modifier.testTag(UsageTags.CREDIT).semantics(mergeDescendants = true) {}) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.usage_credit_title), style = PaiType.row, color = colors.on)
            Bar(share.percentLeft.toDouble(), null, fill, null)
            Ends(
                stringResource(R.string.usage_left, share.percentLeft),
                refills?.let { stringResource(R.string.usage_credit_refills, it) },
            )
            note?.let { Text(it, style = PaiType.body2, color = colors.on2) }
        }
    }
}

/** The fill is what is left, the tick what a steady pace would have left. */
@Composable
private fun Bar(
    percent: Double,
    linePercent: Double?,
    fill: Color,
    description: String?,
) {
    val colors = PaiColors.current
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(10.dp)
            .background(colors.field, CircleShape)
            .semantics { if (description != null) contentDescription = description },
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth((percent.coerceIn(0.0, FULL) / FULL).toFloat())
                .clip(CircleShape)
                .background(fill),
        )
        linePercent?.let {
            Box(
                Modifier
                    .fillMaxHeight()
                    .width(2.dp)
                    .offset(x = maxWidth * (it.coerceIn(0.0, FULL) / FULL).toFloat() - 1.dp)
                    .background(colors.on),
            )
        }
    }
}

@Composable
internal fun HowUsageWorks(onBack: () -> Unit) {
    PaiScaffold(topBar = { PushedBar(stringResource(R.string.usage_how), onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            listOf(
                R.string.usage_how_limits_title to R.string.usage_how_limits,
                R.string.usage_how_guest_title to R.string.usage_how_guest,
                R.string.usage_how_mistral_title to R.string.usage_how_mistral,
                R.string.usage_how_ultrafast_title to R.string.usage_how_ultrafast,
                R.string.usage_how_alert_title to R.string.usage_how_alert,
            ).forEach { (title, text) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(title), style = PaiType.row, color = PaiColors.current.on)
                    Text(stringResource(text), style = PaiType.body, color = PaiColors.current.on2)
                }
            }
        }
    }
}

private const val FULL = 100.0
