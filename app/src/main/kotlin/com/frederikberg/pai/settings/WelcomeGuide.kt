package com.frederikberg.pai.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.HelpGuideStep
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.HelpStore
import kotlinx.coroutines.launch

object WelcomeGuideTags {
    const val GUIDE = "welcome-guide"
    const val SKIP = "welcome-guide-skip"
    const val NEXT = "welcome-guide-next"
    const val BACK = "welcome-guide-back"
}

/**
 * Opens the welcome guide once for each person signing in on this phone, and whenever Help asks for
 * it, unless a link opened the app on a place of its own. Drawn over every screen of the signed-in app. A fixture run opens it only from Help, so it never
 * stands over a screen a test or a screenshot is after.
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
 * The guide: a few cards, one idea each, swiped or stepped through with Next. Skip, Back from the
 * system and the last card's button all end it.
 */
@Composable
fun WelcomeGuide(
    steps: List<HelpGuideStep>,
    onDone: () -> Unit,
) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        WelcomeGuideCards(steps, onDone)
    }
}

/** The cards themselves, without the dialog around them. */
@Composable
fun WelcomeGuideCards(
    steps: List<HelpGuideStep>,
    onDone: () -> Unit,
) {
    val pager = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage >= steps.size - 1
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize().testTag(WelcomeGuideTags.GUIDE),
    ) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Dots(steps.size, pager.currentPage, Modifier.weight(1f))
                TextButton(onClick = onDone, modifier = Modifier.testTag(WelcomeGuideTags.SKIP)) {
                    Text(stringResource(R.string.settings_guide_skip))
                }
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { page -> Card(steps[page]) }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (pager.currentPage > 0) {
                    TextButton(
                        onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                        modifier = Modifier.testTag(WelcomeGuideTags.BACK),
                    ) { Text(stringResource(R.string.settings_guide_back)) }
                }
                Button(
                    onClick = {
                        if (last) {
                            onDone()
                        } else {
                            scope.launch {
                                pager.animateScrollToPage(
                                    pager.currentPage + 1,
                                )
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).height(52.dp).testTag(WelcomeGuideTags.NEXT),
                ) { Text(stringResource(if (last) R.string.settings_guide_done else R.string.settings_guide_next)) }
            }
        }
    }
}

@Composable
private fun Dots(
    count: Int,
    current: Int,
    modifier: Modifier,
) {
    val label = stringResource(R.string.settings_guide_progress, current + 1, count)
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier.semantics { contentDescription = label },
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (index == current) 20.dp else 6.dp)
                    .background(
                        if (index ==
                            current
                        ) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                        CircleShape,
                    ),
            )
        }
    }
}

@Composable
private fun Card(step: HelpGuideStep) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        step.symbol?.let {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(64.dp),
            ) { Box(contentAlignment = Alignment.Center) { HelpSymbol(it, size = 30.dp) } }
            Spacer(Modifier.height(4.dp))
        }
        Text(step.title, style = MaterialTheme.typography.headlineSmall)
        Text(step.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        step.entries.forEach { HelpEntryRow(it) }
    }
}
