package com.frederikberg.pai.start

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.HelpEntry
import com.frederikberg.pai.contract.HelpGuideStep
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.HelpStore
import com.frederikberg.pai.sessions.STATE_SLOT
import com.frederikberg.pai.sessions.StateSign
import com.frederikberg.pai.settings.helpStore
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch

object WelcomeGuideTags {
    const val GUIDE = "welcome-guide"
    const val SKIP = "welcome-guide-skip"
    const val NEXT = "welcome-guide-next"
}

/**
 * Opens the welcome guide once for each person signing in on this phone, and whenever Help asks for
 * it, unless a link opened the app on a place of its own. Drawn over every screen of the signed-in app. A fixture run
 * opens it only from Help, so it never stands over a screen a test or a screenshot is after.
 */
@Composable
fun WelcomeGuideHost(
    graph: AppGraph,
    connection: Connection,
) {
    val store = graph.helpStore(connection)
    val state by store.state.collectAsState()
    val me by connection.me.me.collectAsState()
    val capabilities by connection.me.capabilities.collectAsState()
    val identity = me?.identity
    LaunchedEffect(store, identity) {
        if (!graph.fixtureMode) identity?.let { store.offerGuide(it) { graph.deepLinks.linked } }
    }
    val steps = state.document?.guide.orEmpty()
    if (!state.guideShowing || steps.isEmpty()) return
    WelcomeGuide(
        steps = steps.map { it.copy(entries = HelpStore.entries(it.entries, capabilities)) },
        onDone = { store.dismissGuide(identity) },
    )
}

/**
 * The guide: a few pages over the whole screen, one idea each, swiped or stepped through with Next. Back goes a page
 * back; Skip, Back on the first page and the last page's button end it.
 */
@Composable
fun WelcomeGuide(
    steps: List<HelpGuideStep>,
    onDone: () -> Unit,
) {
    val pager = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage >= steps.size - 1
    val name = steps[pager.currentPage].title

    fun turn(by: Int) {
        scope.launch { pager.animateScrollToPage(pager.currentPage + by) }
    }
    BackHandler { if (pager.currentPage > 0) turn(-1) else onDone() }
    Column(
        Modifier
            .fillMaxSize()
            .background(PaiColors.current.bg)
            // Nothing of the screen under the guide takes a tap that misses its buttons.
            .pointerInput(Unit) { detectTapGestures { } }
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .semantics {
                paneTitle = name
                isTraversalGroup = true
            }.testTag(WelcomeGuideTags.GUIDE),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page -> Page(steps[page]) }
        Dots(steps.size, pager.currentPage)
        Column(
            Modifier
                .widthIn(
                    max = 480.dp,
                ).fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
        ) {
            PaiButton(
                stringResource(if (last) R.string.guide_start else R.string.guide_next),
                onClick = { if (last) onDone() else turn(1) },
                modifier = Modifier.fillMaxWidth().testTag(WelcomeGuideTags.NEXT),
            )
            // The place stays taken on the last page, so Next does not move under the finger.
            Box(Modifier.fillMaxWidth().height(56.dp), contentAlignment = Alignment.Center) {
                if (!last) {
                    PaiButton(
                        stringResource(R.string.guide_skip),
                        onDone,
                        Modifier.testTag(WelcomeGuideTags.SKIP),
                        style = PaiButtonStyle.Text,
                    )
                }
            }
        }
    }
}

@Composable
private fun Dots(
    count: Int,
    current: Int,
) {
    val label = stringResource(R.string.guide_progress, current + 1, count)
    val colors = PaiColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 16.dp).semantics { contentDescription = label },
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .height(8.dp)
                    .width(if (index == current) 24.dp else 8.dp)
                    .background(if (index == current) colors.accent else colors.outline, CircleShape),
            )
        }
    }
}

@Composable
private fun Page(step: HelpGuideStep) {
    val colors = PaiColors.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .verticalScroll(rememberScrollState())
                    .widthIn(max = 480.dp)
                    .padding(horizontal = 24.dp, vertical = 32.dp),
        ) {
            GuideIcon(step)
            Text(
                step.title,
                style = PaiType.headline,
                color = colors.on,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 28.dp).semantics { heading() },
            )
            Text(
                step.text,
                style = PaiType.body,
                color = colors.on2,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp),
            )
            if (step.entries.isNotEmpty()) {
                PaiGroup(Modifier.padding(top = 24.dp)) { step.entries.forEach { Entry(it) } }
            }
        }
    }
}

/** The sign the server names for the card, so that a card and the screen it speaks of show the same thing. */
@Composable
private fun GuideIcon(step: HelpGuideStep) {
    val sign = step.symbol?.let(Sign::of)
    when {
        sign != null -> IconSquare(sign.filled, sign.hue.paiHue ?: PaiHue.Blue, size = 96.dp)
        step.id == STATES -> IconSquare(Sign.Read.filled, PaiHue.Green, size = 96.dp)
        else -> PaiMark(size = 96.dp)
    }
}

@Composable
private fun Entry(entry: HelpEntry) {
    val state = entry.symbol?.takeIf { it.startsWith(STATE) }?.removePrefix(STATE)
    PaiRow(
        title = entry.name,
        second = entry.text,
        secondLines = Int.MAX_VALUE,
        atFirstLine = true,
        leading = state?.let { { StateSign(DisplayState(it), Modifier.width(STATE_SLOT)) } },
    )
}

private const val STATES = "states"
private const val STATE = "state:"
