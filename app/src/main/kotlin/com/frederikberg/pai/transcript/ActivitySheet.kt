package com.frederikberg.pai.transcript

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.transcript.ActivitySheetContent
import com.frederikberg.pai.kit.transcript.ActivityStep
import com.frederikberg.pai.kit.transcript.ActivitySummary
import com.frederikberg.pai.kit.transcript.CardBody
import com.frederikberg.pai.kit.transcript.FollowLatch
import com.frederikberg.pai.kit.transcript.RowBounds
import com.frederikberg.pai.kit.transcript.SheetEntry
import com.frederikberg.pai.kit.transcript.StepKind
import com.frederikberg.pai.kit.transcript.StepPart
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.markdown.MarkdownBlocks
import com.frederikberg.pai.ui.markdown.Monospaced
import com.frederikberg.pai.ui.markdown.ReaderText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

object ActivityTags {
    const val LINE = "activity-line"
    const val SHEET = "activity-sheet"
    const val COPY = "activity-copy"
    const val SHOW_ALL = "activity-show-all"
    const val STEPS = "activity-steps"
    const val BETWEEN = "activity-between"

    fun step(key: String) = "activity-step-$key"
}

/** "19 s", "1 min 12 s"; [long] in full words for the sheet. */
@Composable
private fun duration(
    seconds: Double,
    long: Boolean,
): String {
    val whole = seconds.roundToInt().coerceAtLeast(1)
    return when {
        whole >= 60 -> stringResource(R.string.transcript_minutes_seconds, whole / 60, whole % 60)
        long -> pluralStringResource(R.plurals.transcript_seconds, whole, whole)
        else -> stringResource(R.string.transcript_seconds_short, whole)
    }
}

@Composable
private fun steps(count: Int): String = pluralStringResource(R.plurals.transcript_steps, count, count)

@Composable
private fun summaryWords(summary: ActivitySummary): String =
    stringResource(
        when (summary) {
            ActivitySummary.Thought -> R.string.transcript_activity_thought
            ActivitySummary.LookedUp -> R.string.transcript_activity_looked_up
            ActivitySummary.ThoughtAndLookedUp -> R.string.transcript_activity_thought_looked_up
            ActivitySummary.Worked -> R.string.transcript_activity_worked
            ActivitySummary.AskedHelper -> R.string.transcript_activity_helper
            ActivitySummary.Checked -> R.string.transcript_activity_checked
        },
    )

/** What PAI is at in this step, while it is at it. */
@Composable
private fun doing(kind: StepKind): String =
    stringResource(
        when (kind) {
            StepKind.Thought -> R.string.transcript_doing_thought
            StepKind.WebSearch -> R.string.transcript_doing_web_search
            StepKind.WebPage -> R.string.transcript_doing_web_page
            StepKind.File -> R.string.transcript_doing_file
            StepKind.FileSearch -> R.string.transcript_doing_file_search
            StepKind.Change -> R.string.transcript_doing_change
            StepKind.Command -> R.string.transcript_doing_command
            StepKind.Helper -> R.string.transcript_doing_helper
            StepKind.Skill -> R.string.transcript_doing_skill
            StepKind.Tool -> R.string.transcript_doing_tool
            StepKind.Checks -> R.string.transcript_doing_checks
            StepKind.Note -> R.string.sessions_state_working
        },
    )

/** How long the words of a running line stand at least, so that quick steps are skipped instead of flashing by. */
private const val STANDS_MS = 1_500L

/** [value], renewed at most every [STANDS_MS] and always ending on the newest. */
@Composable
private fun <T> unhurried(value: T): T {
    val newest by rememberUpdatedState(value)
    var shown by remember { mutableStateOf(value) }
    LaunchedEffect(Unit) {
        snapshotFlow { newest }.conflate().collect {
            shown = it
            delay(STANDS_MS)
        }
    }
    return shown
}

/**
 * All the work between two messages as one quiet line that opens the sheet. Its height is fixed for the
 * text size, so it stays the same while steps arrive: what does not fit is left out, the length first, then the number
 * of steps, and last how many of them did not work; all of it is in the sheet. While the work goes on, the line names
 * the step PAI is at instead of summing up.
 */
@Composable
internal fun ActivityLine(
    row: TranscriptRow.Activity,
    running: Boolean,
    onOpen: () -> Unit,
) {
    val colors = PaiColors.current
    val style = PaiType.body2
    val goingOn = running && row.trailing
    val (kind, count) =
        if (goingOn) unhurried(row.steps.last().kind to row.steps.size) else null to row.steps.size
    val summary = if (kind != null) doing(kind) else summaryWords(row.summary)
    val counted = stringResource(R.string.transcript_joined, summary, steps(count))
    val took = row.tookSeconds?.takeUnless { goingOn }?.let { duration(it, long = false) }
    val timed = took?.let { stringResource(R.string.transcript_joined, counted, it) }
    val red = colors.red.text
    val failed =
        row.steps.count { it.failed }.takeIf { it > 0 && !goingOn }?.let {
            val words = pluralStringResource(R.plurals.transcript_steps_failed, it, it).replace(' ', '\u00A0')
            val apart = stringResource(R.string.transcript_joined, "", "")
            buildAnnotatedString {
                append(apart)
                withStyle(SpanStyle(color = red)) { append(words) }
            }
        }
    val lengths = listOfNotNull(timed, counted, summary).map(::AnnotatedString)
    val candidates = failed?.let { said -> lengths.map { it + said } + lengths.last() } ?: lengths
    val lines = if (isLargeText()) 2 else 1
    val tall = with(LocalDensity.current) { (style.lineHeight * lines).toDp() }
    val measurer = rememberTextMeasurer()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(PaiShapes.chip)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = maxOf(40.dp, tall))
            .testTag(ActivityTags.LINE),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaiIcon(PaiIcons.autoAwesome, null, tint = colors.on2, size = 18.dp)
        BoxWithConstraints(Modifier.weight(1f)) {
            val width = constraints.maxWidth
            val shown =
                remember(candidates, style, width, lines) {
                    candidates.firstOrNull {
                        !measurer
                            .measure(
                                it,
                                style,
                                maxLines = lines,
                                constraints = Constraints(maxWidth = width),
                            ).hasVisualOverflow
                    } ?: lengths.last()
                }
            Text(shown, style = style, color = colors.on2, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
        PaiIcon(PaiIcons.expandMore, null, tint = colors.on3, size = 20.dp)
    }
}

/** What the sheets of a conversation ask of the screen: the text behind a card by its key, copied or on a screen of its own. */
class BodyActions(
    val onCopy: (key: String) -> Unit,
    val onShowAll: (key: String) -> Unit,
    val onLink: (String) -> Unit,
)

/**
 * "What PAI did": the steps of one run, each opening in place to what it holds, one at a time. Opened on
 * the newest work of a running turn it follows it: new steps come in open and in view, across what PAI
 * writes in between, until the reader scrolls away or opens or closes a step herself. From then on
 * nothing she sees moves; scrolling back to the end follows again.
 */
@Composable
fun ActivitySheet(
    rows: List<TranscriptRow>,
    key: String,
    running: Boolean,
    actions: BodyActions,
    onDismiss: () -> Unit,
) {
    val onward = rememberSaveable(key) { ActivitySheetContent.goesOn(rows, key, running) }
    var until by rememberSaveable(key) { mutableStateOf<String?>(null) }
    val content = ActivitySheetContent.of(rows, key, onward, until) ?: return
    // The turn stopped with its text written: a run that starts after this belongs to something else.
    val over = onward && !running && content.entries.lastOrNull() !is SheetEntry.Step
    LaunchedEffect(over, content.lastRun) { if (over) until = content.lastRun }

    val steps = content.steps
    var following by rememberSaveable(key) { mutableStateOf(onward) }
    var byItself by rememberSaveable(key) {
        mutableStateOf(if (onward) content.newestOpen() else listOfNotNull(steps.singleOrNull()?.key))
    }
    var opened by rememberSaveable(key) { mutableStateOf(listOf<String>()) }
    var shut by rememberSaveable(key) { mutableStateOf(listOf<String>()) }
    val open = (byItself + opened).toSet() - shut.toSet()
    val newest = content.newestOpen()
    LaunchedEffect(newest, following) { if (onward && following) byItself = newest }

    val listState = rememberLazyListState(if (onward) content.entries.lastIndex else 0)
    val latch = remember(key) { FollowLatch(following) }
    if (onward) FollowsEnd(listState, latch, following) { following = it }

    val toggle = { step: String ->
        val closing = step in open
        if (onward) {
            opened = if (closing) opened - step else opened + step
            shut = if (closing) shut + step else shut - step
            latch.restoredAwayFromEnd()
            following = false
        } else {
            byItself = emptyList()
            opened = if (closing) emptyList() else listOf(step)
            shut = emptyList()
        }
    }

    val took = content.tookSeconds?.let { duration(it, long = true) }
    val answered = onward && content.ended && content.entries.lastOrNull() is SheetEntry.Wrote
    val end =
        when {
            took != null -> stringResource(R.string.transcript_step_took, took)
            answered -> stringResource(R.string.transcript_sheet_answered)
            else -> null
        }
    val counted = steps(steps.size)
    PaiSheet(
        onDismiss,
        Modifier.testTag(ActivityTags.SHEET),
        title = stringResource(R.string.transcript_activity_title),
        subtitle = if (took == null) counted else stringResource(R.string.transcript_joined, counted, took),
        actions = { CloseButton(onDismiss) },
        scrolls = false,
    ) {
        LazyColumn(
            // A sheet that follows stands at its full height, so that nothing moves as steps arrive.
            Modifier.weight(1f, fill = onward).testTag(ActivityTags.STEPS),
            state = listState,
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            items(content.entries, key = { it.key }) { entry ->
                val last = end == null && entry.key == content.entries.last().key
                when (entry) {
                    is SheetEntry.Step ->
                        Step(entry.step, entry.key in open, actions, last) { toggle(entry.key) }
                    is SheetEntry.Wrote ->
                        Between(PaiIcons.autoAwesome, stringResource(R.string.transcript_sheet_wrote), entry.text, last)
                    is SheetEntry.Asked ->
                        Between(PaiIcons.autoAwesome, stringResource(R.string.transcript_sheet_asked), "", last)
                    is SheetEntry.Stopped ->
                        Between(PaiIcons.info, stringResource(R.string.transcript_interrupted), "", last)
                }
            }
            if (end != null) {
                item(key = "end") {
                    Between(if (took != null) PaiIcons.timer else PaiIcons.check, end, "", last = true)
                }
            }
        }
    }
}

/**
 * Keeps [listState] at its end while [following], and lets go and takes hold again by the reader's own
 * movement alone ([FollowLatch]).
 */
@Composable
private fun FollowsEnd(
    listState: LazyListState,
    latch: FollowLatch,
    following: Boolean,
    onFollowing: (Boolean) -> Unit,
) {
    val changed by rememberUpdatedState(onFollowing)
    // True while the app's own write runs; any other scroll in progress is the reader's.
    val appScrolling = remember { AtomicBoolean(false) }
    LaunchedEffect(listState, following) {
        if (!following) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo }.collect { layout ->
            if (listState.isScrollInProgress || !listState.canScrollForward) return@collect
            latch.appWillScroll()
            appScrolling.set(true)
            try {
                listState.scrollToItem(layout.totalItemsCount - 1, PAST_THE_END)
            } finally {
                appScrolling.set(false)
            }
        }
    }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            when (it) {
                is DragInteraction.Start -> latch.readerBeganMoving()
                is DragInteraction.Stop, is DragInteraction.Cancel ->
                    if (!listState.isScrollInProgress) latch.readerStoppedMoving()
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.distinctUntilChanged().collect { moving ->
            if (!moving) {
                latch.readerStoppedMoving()
            } else if (!appScrolling.get()) {
                latch.readerBeganMoving()
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.canScrollForward)
        }.collect { (_, _, more) -> if (latch.sample(!more)) changed(latch.following) }
    }
}

private const val PAST_THE_END = Int.MAX_VALUE / 2

/** A line of the rail that is not a step: what PAI wrote or asked between them, or how the turn ended. */
@Composable
private fun Between(
    icon: Int,
    title: String,
    text: String,
    last: Boolean,
) {
    val colors = PaiColors.current
    OnRail(icon, failed = false, last = last, Modifier.testTag(ActivityTags.BETWEEN)) {
        Column(Modifier.padding(top = 10.dp, bottom = 10.dp)) {
            Text(title, style = PaiType.body2, color = colors.on2)
            if (text.isNotEmpty()) {
                Text(
                    text,
                    style = PaiType.body2.written,
                    color = colors.on,
                    maxLines = BETWEEN_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val BETWEEN_LINES = 3

@Composable
internal fun CloseButton(onClose: () -> Unit) =
    PaiIconButton(PaiIcons.close, stringResource(R.string.transcript_close), onClose)

private val NODE = 26.dp

/** One node of the rail with what belongs to it at its right. */
@Composable
private fun OnRail(
    icon: Int,
    failed: Boolean,
    last: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = PaiColors.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .drawBehind {
                val x = (NODE / 2 + 3.dp).toPx()
                val end = if (last) 20.dp.toPx() else size.height
                drawRect(colors.hairline, Offset(x - 1.dp.toPx(), 0f), Size(2.dp.toPx(), end))
            },
    ) {
        Box(
            Modifier.padding(top = 4.dp).size(NODE + 6.dp).background(colors.card, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(NODE).background(if (failed) colors.red.container else colors.field, CircleShape),
                contentAlignment = Alignment.Center,
            ) { PaiIcon(icon, null, tint = if (failed) colors.red.text else colors.on2, size = 16.dp) }
        }
        Box(Modifier.weight(1f).padding(start = 9.dp)) { content() }
    }
}

@Composable
private fun Step(
    step: ActivityStep,
    open: Boolean,
    actions: BodyActions,
    last: Boolean,
    onToggle: () -> Unit,
) {
    val colors = PaiColors.current
    val opens = step.parts.isNotEmpty()
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "chevron")
    val state = stringResource(if (open) R.string.transcript_step_open else R.string.transcript_step_closed)
    OnRail(
        if (step.failed) Sign.Attention.icon else icon(step.kind),
        step.failed,
        last,
        Modifier
            .then(if (opens) Modifier.clickable(role = Role.Button, onClick = onToggle) else Modifier)
            .then(if (opens) Modifier.semantics { stateDescription = state } else Modifier)
            .testTag(ActivityTags.step(step.key)),
    ) {
        Column(Modifier.animateContentSize().padding(top = 9.dp, bottom = 12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title(step), style = PaiType.row, color = colors.on, modifier = Modifier.weight(1f))
                if (opens) PaiIcon(PaiIcons.expandMore, null, Modifier.rotate(turn), tint = colors.on3, size = 22.dp)
            }
            Preview(step)
            if (open && opens) StepBody(step, actions)
        }
    }
}

@Composable
private fun Preview(step: ActivityStep) {
    val colors = PaiColors.current
    val more = step.moreFiles.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.transcript_more_files, it, it) }
    if (step.preview.isEmpty() && more == null) return
    val text =
        buildAnnotatedString {
            append(step.preview)
            if (step.added > 0) withStyle(SpanStyle(color = colors.green.text)) { append("  +${step.added}") }
            if (step.removed > 0) withStyle(SpanStyle(color = colors.red.text)) { append("  −${step.removed}") }
            more?.let { append("  $it") }
        }
    Text(
        text,
        style = if (step.kind == StepKind.Note || step.kind == StepKind.Checks) PaiType.body2 else PaiType.mono,
        color = if (step.failed) colors.red.text else colors.on2,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 2.dp),
    )
}

@Composable
private fun StepBody(
    step: ActivityStep,
    actions: BodyActions,
) {
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        step.parts.forEach { part ->
            Body(part, prose = step.kind == StepKind.Thought || step.kind == StepKind.Note, actions)
        }
        PaiChip(
            stringResource(R.string.transcript_copy),
            Modifier.testTag(ActivityTags.COPY),
            icon = PaiIcons.contentCopy,
            onClick = { actions.onCopy((step.parts.firstOrNull { it.diff } ?: step.parts.last()).key) },
        )
    }
}

/** A bounded body: as much as [RowBounds] allows, and the way to the rest. */
@Composable
private fun Body(
    part: StepPart,
    prose: Boolean,
    actions: BodyActions,
) {
    BoundedBox(
        maxHeightPx = linesHeightPx(RowBounds.CARD_LINES, PaiType.body2),
        cut = part.body.cut,
        trailer = { ShowAll(Modifier.testTag(ActivityTags.SHOW_ALL)) { actions.onShowAll(part.key) } },
    ) {
        when (val body = part.body) {
            is CardBody.Markdown ->
                MarkdownBlocks(
                    body.blocks,
                    style = PaiType.body2,
                    color = PaiColors.current.on2,
                    onLink = actions.onLink,
                )
            is CardBody.Plain ->
                when {
                    part.diff -> DiffLines(body.text.shown)
                    prose ->
                        ReaderText(AnnotatedString(body.text.shown), PaiType.body2, color = PaiColors.current.on2)
                    else -> Monospaced(body.text.shown)
                }
        }
    }
}

/** A change line by line, what came in on green and what went on red, the signs kept. */
@Composable
private fun DiffLines(text: String) {
    val colors = PaiColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(PaiShapes.field)
            .background(colors.field)
            .padding(vertical = 8.dp),
    ) {
        text.split('\n').forEach { line ->
            val hue =
                when (line.firstOrNull()) {
                    '+' -> colors.green
                    '-' -> colors.red
                    else -> null
                }
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (hue != null) Modifier.background(hue.container) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 1.dp),
            ) {
                val ink = hue?.text ?: colors.on
                Text(line.take(1).ifBlank { " " }, style = PaiType.mono, color = ink, modifier = Modifier.width(14.dp))
                Text(line.drop(1), style = PaiType.mono, color = ink)
            }
        }
    }
}

@Composable
private fun title(step: ActivityStep): String {
    val name =
        when (step.kind) {
            StepKind.Thought ->
                stringResource(
                    if (step.withheld) R.string.transcript_step_withheld else R.string.transcript_step_thought,
                )
            StepKind.WebSearch -> stringResource(R.string.transcript_step_web_search)
            StepKind.WebPage -> stringResource(R.string.transcript_step_web_page)
            StepKind.File -> stringResource(R.string.transcript_step_file)
            StepKind.FileSearch -> stringResource(R.string.transcript_step_file_search)
            StepKind.Change -> stringResource(R.string.transcript_step_change)
            StepKind.Command -> stringResource(R.string.transcript_step_command)
            StepKind.Helper -> stringResource(R.string.transcript_step_helper)
            StepKind.Skill -> stringResource(R.string.transcript_step_skill)
            StepKind.Tool -> stringResource(R.string.transcript_step_tool, step.tool.orEmpty())
            StepKind.Checks -> stringResource(R.string.transcript_step_checks)
            StepKind.Note -> stringResource(R.string.transcript_step_note)
        }
    return if (step.failed) stringResource(R.string.transcript_step_failed, name) else name
}

private fun icon(kind: StepKind): Int =
    when (kind) {
        StepKind.Thought -> PaiIcons.psychology
        StepKind.WebSearch -> PaiIcons.travelExplore
        StepKind.WebPage, StepKind.File -> PaiIcons.draft
        StepKind.FileSearch -> PaiIcons.search
        StepKind.Change -> PaiIcons.editNote
        StepKind.Command -> Sign.Terminal.icon
        StepKind.Helper -> Sign.Subagents.icon
        StepKind.Skill -> Sign.Skill.icon
        StepKind.Tool -> PaiIcons.build
        StepKind.Checks -> PaiIcons.rule
        StepKind.Note -> PaiIcons.info
    }
