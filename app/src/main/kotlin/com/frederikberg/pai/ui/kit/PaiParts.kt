package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/** Whether the person's text is so large that things beside each other go below each other. */
@Composable
@ReadOnlyComposable
fun isLargeText(): Boolean = LocalDensity.current.fontScale >= LARGE_TEXT

private const val LARGE_TEXT = 1.3f

/** A word a notice offers to act on. */
@Immutable
data class NoticeAction(
    val text: String,
    val onClick: () -> Unit,
)

/** Something true of the whole app that keeps a person from what they want: the sentence, and what they can do. */
@Immutable
data class ServiceNotice(
    val text: String,
    val action: NoticeAction? = null,
)

/** Something the person should know before they go on: amber, or red when it went wrong. [title] is bold over [text]. */
@Composable
fun NoticeCard(
    text: String,
    modifier: Modifier = Modifier,
    title: String? = null,
    hue: PaiHue = PaiHue.Amber,
    icon: Int? = null,
    action: NoticeAction? = null,
) {
    val colors = PaiColors.current.hue(hue)
    Column(
        modifier
            .fillMaxWidth()
            .clip(PaiShapes.card)
            .background(colors.container)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (action == null) 14.dp else 4.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) PaiIcon(icon, null, tint = colors.text)
            Column {
                if (title != null) Text(title, style = PaiType.label, color = colors.text)
                Text(text, style = PaiType.body2, color = colors.text)
            }
        }
        action?.let {
            Text(
                it.text,
                style = PaiType.button,
                color = colors.text,
                modifier =
                    Modifier
                        .align(Alignment.End)
                        .clip(PaiShapes.chip)
                        .clickable(role = Role.Button, onClick = it.onClick)
                        .padding(horizontal = 12.dp, vertical = 14.dp),
            )
        }
    }
}

/** The same as one line under a bar, for what the person already knows from Home. */
@Composable
internal fun NoticeStrip(notice: ServiceNotice) {
    val colors = PaiColors.current.amber
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .background(colors.container)
                .then(notice.action?.let { Modifier.clickable(role = Role.Button, onClick = it.onClick) } ?: Modifier)
                .heightIn(min = 40.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(notice.text, style = PaiType.body2, color = colors.text, modifier = Modifier.weight(1f))
        notice.action?.let { Text(it.text, style = PaiType.label, color = colors.text) }
    }
}

/** What a list says while it holds nothing: what belongs here and, with [action], the step that puts something in it. */
@Composable
fun EmptyState(
    icon: Int,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    hue: PaiHue = PaiHue.Grey,
    action: NoticeAction? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
    ) {
        IconSquare(icon, hue, Modifier.padding(bottom = 8.dp), size = 64.dp)
        Text(
            title,
            style = PaiType.title,
            color = PaiColors.current.on,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text,
            style = PaiType.body,
            color = PaiColors.current.on2,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 320.dp),
        )
        action?.let { PaiButton(it.text, it.onClick, Modifier.padding(top = 12.dp), PaiButtonStyle.Tonal) }
    }
}

/** The word a page shows under its title while its first answer is on the way and nothing is kept from before. */
@Composable
fun LoadingText(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.kit_loading),
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/**
 * Pulling [content] down asks for it again; the indicator moves only while [refreshing]. A large title above it that was
 * scrolled away comes back first: the pull takes whatever a list at its top leaves over, so the title is served inside it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PaiRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val state = rememberPullToRefreshState()
    val title = LocalBarCollapse.current
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
        state = state,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = state,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = PaiColors.current.accentContainer,
                color = PaiColors.current.onAccentContainer,
            )
        },
    ) {
        Box(if (title != null) Modifier.nestedScroll(title.expandingOnly) else Modifier) { content() }
    }
}

/** Home's way into a new conversation: a tap types, the microphone speaks. */
@Composable
fun AskPill(
    onTap: () -> Unit,
    onMic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .softShadow(PaiShapes.pill)
                .clip(PaiShapes.pill)
                .background(colors.card)
                .clickable(role = Role.Button, onClick = onTap)
                .heightIn(min = 64.dp)
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
    ) {
        PaiIcon(PaiIcons.autoAwesome, null, tint = colors.assistant)
        Text(
            stringResource(R.string.kit_ask),
            style = PaiType.body,
            color = colors.on3,
            modifier = Modifier.weight(1f),
        )
        PaiCircleButton(PaiIcons.mic, stringResource(R.string.kit_ask_by_voice), onMic)
    }
}

/**
 * The row "Report a problem", the same words, icon and place to go everywhere; a dot says a report still waits here. In a
 * sheet it closes that first, so the way back leads to the screen the problem was on and not into its menu.
 */
@Composable
fun ReportProblemEntry(
    modifier: Modifier = Modifier,
    sessionId: String? = null,
    squareIcon: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val header = LocalAppHeader.current
    val sheet = LocalPaiSheet.current
    val drawn = Sign.ReportProblem.hue.drawn(PaiColors.current)
    val report = { header?.onReportProblem?.invoke(sessionId) ?: Unit }
    PaiRow(
        title = stringResource(R.string.kit_report_problem),
        modifier = modifier,
        leading = {
            if (squareIcon) {
                IconSquare(Sign.ReportProblem.filled, drawn, size = 32.dp)
            } else {
                PaiIcon(Sign.ReportProblem.filled, null, tint = drawn.text)
            }
        },
        second = if (header?.reportWaiting == true) stringResource(R.string.kit_report_waiting) else null,
        // A report still waiting is a state, not the sign: the dot keeps its own amber.
        trailing = { if (header?.reportWaiting == true) StateDot(PaiColors.current.amber.solid) },
        opens = RowOpens.Place,
        onClick = onClick ?: { sheet?.close(report) ?: report() },
    )
}
