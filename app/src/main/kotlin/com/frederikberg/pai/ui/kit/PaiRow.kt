package com.frederikberg.pai.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlin.math.max

/** What a row says it does when it is tapped: the mark at its right end. */
@Immutable
sealed interface RowOpens {
    /** No mark: the row does nothing, or does something at once ("Copy link"). */
    data object Nothing : RowOpens

    /** Leads to another place. */
    data object Place : RowOpens

    /** Opens under itself; the mark turns over while it is [open]. */
    data class Here(
        val open: Boolean,
    ) : RowOpens
}

/**
 * The one list row: a [title], a [second] line, [marks] (tags and small icons that wrap), a [value] at the right, and
 * whatever control stands in [trailing].
 *
 * A row without [onClick] has no ripple; what it opens is drawn from [opens]. The value keeps to the title's line
 * while the title has most of the width, and moves below it, in front of the marks, when large text or a long value
 * would squeeze the title.
 *
 * [atFirstLine] aligns [leading] and the value with the title's first line (a list of titles of different lengths);
 * otherwise they are centred on the row (settings, a sheet's actions).
 */
@Composable
fun PaiRow(
    title: String,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    second: String? = null,
    value: String? = null,
    marks: (@Composable FlowRowScope.() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    opens: RowOpens = RowOpens.Nothing,
    atFirstLine: Boolean = false,
    titleIcon: Int? = null,
    titleStyle: TextStyle = PaiType.row,
    titleLines: Int = 2,
    secondStyle: TextStyle = PaiType.body2,
    secondLines: Int = 2,
    valueStyle: TextStyle = if (atFirstLine) PaiType.meta else PaiType.body2,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = if (atFirstLine) 12.dp else 10.dp),
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    PaiRow(
        title = AnnotatedString(title),
        modifier = modifier,
        leading = leading,
        second = second?.let(::AnnotatedString),
        value = value,
        marks = marks,
        trailing = trailing,
        opens = opens,
        atFirstLine = atFirstLine,
        titleIcon = titleIcon,
        titleStyle = titleStyle,
        titleLines = titleLines,
        secondStyle = secondStyle,
        secondLines = secondLines,
        valueStyle = valueStyle,
        padding = padding,
        onLongClick = onLongClick,
        onClick = onClick,
    )
}

/** The same row for a [title] or [second] line with colours inside it: matched words, "5 for today · 1 late". */
@Composable
fun PaiRow(
    title: AnnotatedString,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    second: AnnotatedString? = null,
    value: String? = null,
    marks: (@Composable FlowRowScope.() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    opens: RowOpens = RowOpens.Nothing,
    atFirstLine: Boolean = false,
    titleIcon: Int? = null,
    titleStyle: TextStyle = PaiType.row,
    titleLines: Int = 2,
    secondStyle: TextStyle = PaiType.body2,
    secondLines: Int = 2,
    valueStyle: TextStyle = if (atFirstLine) PaiType.meta else PaiType.body2,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = if (atFirstLine) 12.dp else 10.dp),
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = PaiColors.current
    val press =
        when {
            onClick != null || onLongClick != null ->
                Modifier.combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick ?: {})
            else -> Modifier.semantics(mergeDescendants = true) {}
        }
    Layout(
        modifier =
            modifier
                .fillMaxWidth()
                .then(press)
                .heightIn(min = 56.dp)
                .padding(padding),
        content = {
            Text(
                text = if (titleIcon == null) title else title.withIcon(),
                style = titleStyle,
                color = titleStyle.color.takeOrElse { colors.on },
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
                inlineContent = titleIcon?.let { mapOf(ICON to inlineIcon(it)) }.orEmpty(),
                modifier = Modifier.layoutId(Part.Title),
            )
            if (leading != null) {
                Row(Modifier.layoutId(Part.Leading)) {
                    CompositionLocalProvider(LocalContentColor provides colors.on2, content = leading)
                }
            }
            if (value != null) {
                Text(
                    value,
                    style = valueStyle,
                    color = valueStyle.color.takeOrElse { if (atFirstLine) colors.on3 else colors.on2 },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.layoutId(Part.Value),
                )
            }
            if (second != null) {
                Text(
                    second,
                    style = secondStyle,
                    color = secondStyle.color.takeOrElse { colors.on2 },
                    maxLines = secondLines,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.layoutId(Part.Second),
                )
            }
            if (marks != null) {
                FlowRow(
                    modifier = Modifier.layoutId(Part.Marks),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    content = marks,
                )
            }
            if (trailing != null || opens != RowOpens.Nothing) {
                Row(
                    Modifier.layoutId(Part.Trailing),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    trailing?.invoke()
                    RowMark(opens)
                }
            }
        },
    ) { measurables, constraints ->
        val gap = 14.dp.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)

        fun part(id: Part): Measurable? = measurables.firstOrNull { it.layoutId == id }

        fun Measurable?.within(width: Int): Placeable? = this?.measure(loose.copy(maxWidth = width.coerceAtLeast(0)))

        val lead = part(Part.Leading).within(constraints.maxWidth)
        val end = part(Part.Trailing).within(constraints.maxWidth)
        val textX = lead?.let { it.width + gap } ?: 0
        val textWidth = (constraints.maxWidth - textX - (end?.let { it.width + gap } ?: 0)).coerceAtLeast(0)

        val titlePart = part(Part.Title)!!
        val valuePart = part(Part.Value)
        val valueWidth = valuePart?.maxIntrinsicWidth(Constraints.Infinity) ?: 0
        val beside =
            valuePart != null &&
                (
                    valueWidth + gap <= textWidth * (1 - TITLE_SHARE) ||
                        titlePart.maxIntrinsicWidth(Constraints.Infinity) + gap + valueWidth <= textWidth
                )
        val lineWidth = if (beside) textWidth - valueWidth - gap else textWidth
        val titleBox = titlePart.within(lineWidth)!!
        val valueBox = valuePart.within(textWidth)
        val secondBox = part(Part.Second).within(lineWidth)

        val below = valueBox != null && !beside
        val beforeMarks = if (below) valueWidth + 8.dp.roundToPx() else 0
        val marksPart = part(Part.Marks)
        val marksShareLine = below && marksPart != null && beforeMarks <= textWidth / 2
        // Beside a value the marks keep to the title's column, as the second line does, or they run into it.
        val marksBox =
            marksPart.within(
                when {
                    marksShareLine -> textWidth - beforeMarks
                    below -> textWidth
                    else -> lineWidth
                },
            )

        val small = 4.dp.roundToPx()
        var y = titleBox.height
        val valueY = if (below) y + small else 0
        var marksY = 0
        if (below && !marksShareLine) y = valueY + valueBox.height
        if (marksBox != null) {
            marksY = y + small
            y = marksY + marksBox.height
            if (marksShareLine) y = max(y, valueY + valueBox.height)
        }
        val secondY = y
        y += secondBox?.height ?: 0

        // The first line's own height, whatever the font puts above and below its letters.
        val firstLine =
            if (titleStyle.lineHeight.isSp) {
                titleStyle.lineHeight.roundToPx().coerceAtMost(
                    titleBox.height,
                )
            } else {
                titleBox.height
            }
        val height =
            listOf(constraints.minHeight, y, lead?.height ?: 0, end?.height ?: 0, valueBox?.height ?: 0).max()
        // A single line in a tall row sits in its middle; so does everything of a centred row.
        val top = if (atFirstLine && y > firstLine) 0 else (height - y) / 2

        layout(constraints.maxWidth, height) {
            titleBox.placeRelative(textX, top)
            secondBox?.placeRelative(textX, top + secondY)
            lead?.placeRelative(0, if (atFirstLine) top + (firstLine - lead.height) / 2 else (height - lead.height) / 2)
            end?.placeRelative(constraints.maxWidth - end.width, (height - end.height) / 2)
            if (valueBox != null) {
                if (below) {
                    val onMarks = if (marksShareLine) (marksBox!!.firstRow(valueBox) - valueBox.height) / 2 else 0
                    valueBox.placeRelative(textX, top + valueY + onMarks)
                } else {
                    val atRight = textX + textWidth - valueBox.width
                    val valueTop =
                        if (atFirstLine) {
                            top + titleBox[FirstBaseline] - valueBox[FirstBaseline]
                        } else {
                            (height - valueBox.height) / 2
                        }
                    valueBox.placeRelative(atRight, valueTop)
                }
            }
            marksBox?.placeRelative(textX + if (marksShareLine) beforeMarks else 0, top + marksY)
        }
    }
}

private enum class Part { Title, Leading, Value, Second, Marks, Trailing }

/** The share of the text's width a title keeps before its value moves below it. */
private const val TITLE_SHARE = 0.6f

/** The height of the first row of marks, near enough for one value beside them: all of it while they fit in one row. */
private fun Placeable.firstRow(value: Placeable): Int = if (height <= value.height * 2) height else value.height

private const val ICON = "icon"

private fun AnnotatedString.withIcon(): AnnotatedString =
    buildAnnotatedString {
        append(this@withIcon)
        append("\u00A0")
        appendInlineContent(ICON, "\uFFFD")
    }

private fun inlineIcon(icon: Int) =
    InlineTextContent(Placeholder(1.1.em, 1.1.em, PlaceholderVerticalAlign.TextCenter)) {
        PaiIcon(icon, null, tint = PaiColors.current.on3, size = 16.dp)
    }

/** The chevron of a row that opens something. */
@Composable
fun RowMark(opens: RowOpens) {
    val color = PaiColors.current.on3
    when (opens) {
        RowOpens.Nothing -> Unit
        RowOpens.Place -> PaiIcon(PaiIcons.chevronRight, null, tint = color, size = 20.dp)
        is RowOpens.Here -> {
            val turn by animateFloatAsState(if (opens.open) 180f else 0f, label = "chevron")
            PaiIcon(
                PaiIcons.expandMore,
                null,
                Modifier.graphicsLayer { rotationZ = turn },
                tint = color,
                size = 22.dp,
            )
        }
    }
}
