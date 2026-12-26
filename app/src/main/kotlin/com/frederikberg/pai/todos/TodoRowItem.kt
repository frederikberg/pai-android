package com.frederikberg.pai.todos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoStatus
import com.frederikberg.pai.kit.todos.DayTone
import com.frederikberg.pai.kit.todos.TodoDates
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.kit.todos.TodoRow
import com.frederikberg.pai.kit.todos.repeatOf
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.Tag
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import java.time.LocalDate
import java.time.LocalTime

/**
 * One todo, the same on every page: its ring, its title, the day at the right and one line of marks. [selected] is
 * null outside a selection; in one the ring is a check box and a press on the row chooses it, which the caller's
 * [onOpen] does. [trailing] is a control at the end (a handle to drag it by).
 */
@Composable
fun TodoRowItem(
    row: TodoRow,
    look: TodoRowLook,
    canTick: Boolean,
    onTick: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    onLongPress: (() -> Unit)? = null,
    /** Names the parent of a subtask; false where the parent stands above it. */
    showParent: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = PaiColors.current
    val context = LocalContext.current
    val todo = row.todo
    val day = todo.whenDay
    val planned =
        when {
            day == null -> null
            look.day?.toString() == day.date -> day.time?.let { TodoWords.time(context, it, day.minutes) }
            else -> TodoWords.planned(context, day, look.today, bare = look.onToday || day.time != null)
        }
    val late = look.countLate.takeIf { it }?.let { TodoWords.daysLate(todo, look.today) }
    val dayInk = if (late != null) DayTone.Late.ink else day?.let { toneOf(it.date, it.time, look).ink } ?: colors.on3
    val date =
        when {
            row.movedOn && planned != null -> stringResource(R.string.todos_next, planned)
            row.done -> null
            late != null -> pluralStringResource(R.plurals.todos_days_late, late, late)
            else -> planned
        }
    val dateStyle = PaiType.meta.copy(fontWeight = FontWeight.SemiBold, color = dayInk)
    // Beside a title in large text the day would leave it too little room.
    val dateBelow = date != null && isLargeText()
    val marks =
        (if (dateBelow) listOf<@Composable () -> Unit>({ Text(date.orEmpty(), style = dateStyle) }) else emptyList()) +
            marksOf(row, look, showParent)
    PaiRow(
        title = row.title,
        leading = {
            if (selected != null) SelectBox(selected) else Tick(row, canTick, onTick)
        },
        second = todo.bodyPreview.takeIf { marks.isEmpty() && it.isNotBlank() && !row.done },
        secondStyle = PaiType.body2.written,
        secondLines = 1,
        value = date.takeUnless { dateBelow },
        valueStyle = dateStyle,
        marks = if (marks.isEmpty()) null else ({ marks.forEach { it() } }),
        trailing = trailing,
        atFirstLine = true,
        titleIcon = if (row.encrypted) PaiIcons.lock else null,
        titleLines = 3,
        titleStyle =
            if (row.done) {
                PaiType.row.written.copy(color = colors.on3, textDecoration = TextDecoration.LineThrough)
            } else {
                PaiType.row.written
            },
        onLongClick = onLongPress,
        onClick = onOpen,
        modifier =
            modifier
                .then(if (selected == true) Modifier.background(colors.accentContainer) else Modifier)
                .testTag(TodosTags.row(todo.id))
                .semantics {
                    if (selected !=
                        null
                    ) {
                        this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = selected
                    }
                },
    )
}

internal fun toneOf(
    date: String,
    time: String?,
    look: TodoRowLook,
) = TodoDates.tone(
    runCatching { LocalDate.parse(date) }.getOrDefault(look.today),
    look.today,
    time?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
    look.clock,
)

/** What is known about a todo besides its day, each as one mark of the line under the title. */
@Composable
private fun marksOf(
    row: TodoRow,
    look: TodoRowLook,
    showParent: Boolean,
): List<@Composable () -> Unit> {
    val colors = PaiColors.current
    val context = LocalContext.current
    val todo = row.todo
    return buildList {
        if (row.pending) add { Mark(PaiIcons.schedule, stringResource(R.string.todos_sending)) }
        row.parentTitle?.takeIf { showParent }?.let { add { Mark(PaiIcons.subdirectoryArrowRight, it) } }
        todo.deadline?.takeIf { !row.done }?.let { due ->
            val date = runCatching { LocalDate.parse(due.date) }.getOrNull() ?: return@let
            val words = TodoWords.day(context, date, look.today)
            val ink = toneOf(due.date, null, look).ink
            add {
                Mark(PaiIcons.flag, words, tint = ink, description = stringResource(R.string.todos_deadline_on, words))
            }
        }
        if (todo.childrenTotal > 0) {
            val done = todo.childrenTotal - todo.childrenOpen
            add {
                Mark(
                    Sign.Todos.icon,
                    stringResource(R.string.todos_done_of, done, todo.childrenTotal),
                    description =
                        pluralStringResource(
                            R.plurals.todos_subtasks_done,
                            todo.childrenTotal,
                            done,
                            todo.childrenTotal,
                        ),
                )
            }
        }
        todo.tags.forEach { tag -> add { Tag(TodoLook.leaf(tag), look.tags.of(tag).colors) } }
        if (todo.hasNudge) {
            add {
                Mark(
                    Sign.Reminder.icon,
                    null,
                    description = stringResource(R.string.todos_has_reminder),
                )
            }
        }
        repeatOf(todo)?.let { rule -> add { Mark(PaiIcons.repeat, TodoWords.repeat(context, rule)) } }
        if (todo.attachments.isNotEmpty()) {
            add { Mark(PaiIcons.attachFile, null, description = stringResource(R.string.todos_has_files)) }
        }
    }
}

@Composable
private fun Mark(
    icon: Int,
    text: String?,
    tint: Color = PaiColors.current.on2,
    description: String? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement =
            androidx.compose.foundation.layout.Arrangement
                .spacedBy(4.dp),
        modifier = if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
    ) {
        PaiIcon(icon, null, tint = tint, size = 15.dp)
        if (text != null) Text(text, style = PaiType.meta, color = tint, maxLines = 1)
    }
}

/** The check box a row's ring turns into while several are chosen. */
@Composable
private fun SelectBox(selected: Boolean) {
    val colors = PaiColors.current
    val shape = RoundedCornerShape(7.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(24.dp)
                .clip(shape)
                .then(if (selected) Modifier.background(colors.accent) else Modifier.border(2.dp, colors.on3, shape)),
    ) { if (selected) PaiIcon(PaiIcons.check, null, tint = colors.onAccent, size = 18.dp) }
}

/**
 * The ring that ticks a todo done or takes the tick back: 48 dp to press, drawn [size]. Its colour is the todo's
 * horizon, a dot in it says it is on the desk; a tick fills it and draws the check.
 */
@Composable
fun Tick(
    row: TodoRow,
    enabled: Boolean,
    onTick: () -> Unit,
    size: Dp = 24.dp,
) {
    val colors = PaiColors.current
    val label =
        stringResource(if (row.done) R.string.todos_mark_open else R.string.todos_mark_done, row.title)
    val filled by animateFloatAsState(if (row.done) 1f else 0f, tween(TICK_MS), label = "tick")
    val ring = row.todo.horizon.ring
    val check = colors.onAccent
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .requiredSize(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = enabled && !row.pending, role = Role.Checkbox, onClick = onTick)
                    .testTag(TodosTags.tick(row.todo.id))
                    .semantics { contentDescription = label },
        ) {
            Canvas(Modifier.size(size)) {
                val line = 2.dp.toPx()
                val outer = this.size.minDimension / 2
                val faint = if (enabled) 1f else 0.4f
                if (filled < 1f) drawCircle(ring, outer - line / 2, style = Stroke(line), alpha = faint)
                if (row.todo.onDesk && filled == 0f) drawCircle(ring, outer * 0.42f, alpha = faint)
                if (filled > 0f) {
                    drawCircle(if (row.todo.status == TodoStatus.Dropped) colors.on3 else colors.accent, outer * filled)
                    val whole =
                        Path().apply {
                            moveTo(this@Canvas.size.width * 0.28f, this@Canvas.size.height * 0.52f)
                            lineTo(this@Canvas.size.width * 0.44f, this@Canvas.size.height * 0.67f)
                            lineTo(this@Canvas.size.width * 0.73f, this@Canvas.size.height * 0.36f)
                        }
                    val measure = PathMeasure().apply { setPath(whole, false) }
                    val drawn = Path()
                    measure.getSegment(0f, measure.length * filled, drawn, true)
                    drawPath(drawn, check, style = Stroke(line * 1.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

private const val TICK_MS = 200
