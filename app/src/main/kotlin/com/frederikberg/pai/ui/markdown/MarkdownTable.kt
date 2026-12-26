package com.frederikberg.pai.ui.markdown

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.markdown.ColumnAlignment
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlin.math.ceil

object MarkdownTableTags {
    const val TABLE = "markdown-table"
    const val OPEN = "markdown-table-open"
}

/** Opens a table on a screen of its own; null where there is no such screen, and a wide table then only scrolls. */
val LocalOpenTable = compositionLocalOf<((MarkdownBlock.Table) -> Unit)?> { null }

private val CELL_SIDE = 13.dp
private val CELL_TOP = 9.dp
private val WIDEST_COLUMN = 220.dp

/** A column squeezed below this breaks every other word; the table scrolls instead. */
private val NARROWEST_COLUMN = 92.dp

/**
 * A table whose columns are as wide as what they hold. One that fits the width, its cells wrapped, fills
 * it. A wider one scrolls sideways in its box, the cut edge faded, with the way to a screen of its own.
 */
@Composable
internal fun MarkdownTable(
    table: MarkdownBlock.Table,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    val look = tableLook(table, onLink)
    val columns = look.columns
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clip(PaiShapes.field)
            .background(colors.card)
            .border(1.dp, colors.hairline, PaiShapes.field)
            .testTag(MarkdownTableTags.TABLE),
    ) {
        val room = constraints.maxWidth
        val fits = columns.sumOf { it.word } <= room
        val widths = remember(columns, room) { if (fits) fitted(columns, room) else columns.map { it.natural } }
        val scroll = rememberScrollState()
        Column {
            Grid(
                look,
                widths,
                table.alignments,
                if (fits) Modifier else Modifier.fadedEdges(scroll, colors.card).horizontalScroll(scroll),
            )
            val open = LocalOpenTable.current
            if (!fits && open != null) OpenWhole { open(table) }
        }
    }
}

/** A table on a screen of its own: no column narrower than it needs, for the screen to move in both directions. */
@Composable
internal fun WholeTable(
    table: MarkdownBlock.Table,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    val look = tableLook(table, onLink)
    Box(modifier) {
        Grid(
            look,
            look.columns.map { it.natural },
            table.alignments,
            Modifier.clip(PaiShapes.field).background(colors.card).border(1.dp, colors.hairline, PaiShapes.field),
        )
    }
}

@Composable
private fun OpenWhole(onClick: () -> Unit) {
    val colors = PaiColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .drawWithContent {
                drawContent()
                drawLine(colors.hairline, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
            }.clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = CELL_SIDE, vertical = 8.dp)
            .testTag(MarkdownTableTags.OPEN),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaiIcon(PaiIcons.openInFull, null, tint = colors.accentText, size = 18.dp)
        Text(stringResource(R.string.transcript_table_open), style = PaiType.label, color = colors.accentText)
    }
}

/** A table's cells as they are drawn, and what its columns ask for. */
private class TableLook(
    val header: List<AnnotatedString>,
    val rows: List<List<AnnotatedString>>,
    val head: TextStyle,
    val cell: TextStyle,
    val columns: List<ColumnSize>,
)

@Composable
private fun tableLook(
    table: MarkdownBlock.Table,
    onLink: (String) -> Unit,
): TableLook {
    val cell = PaiType.body2.written
    val head = cell.copy(fontWeight = FontWeight.SemiBold)
    val header = table.header.map { rememberSpans(it, onLink) }
    val rows = table.rows.map { row -> row.map { rememberSpans(it, onLink) } }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val side = with(density) { (CELL_SIDE * 2).roundToPx() }
    val widest = with(density) { WIDEST_COLUMN.roundToPx() }
    val narrowest = with(density) { NARROWEST_COLUMN.roundToPx() }
    val columns =
        remember(table, cell, density) {
            header.indices.map { column ->
                val sizes =
                    rows.map { measurer.sizes(it[column], cell) } + measurer.sizes(header[column], head)
                val natural = (sizes.maxOf { it.natural } + side).coerceAtMost(widest)
                val word = (sizes.maxOf { it.word } + side).coerceAtMost(natural)
                ColumnSize(word = maxOf(word, minOf(natural, narrowest)), natural = natural)
            }
        }
    return TableLook(header, rows, head, cell, columns)
}

/** What a column needs at least, a word unbroken, and what it takes with every cell on one line. */
private data class ColumnSize(
    val word: Int,
    val natural: Int,
)

private class CellSize(
    val natural: Int,
    val word: Int,
)

private fun TextMeasurer.sizes(
    text: AnnotatedString,
    style: TextStyle,
): CellSize {
    val whole = measure(text, style, softWrap = true)
    return CellSize(
        ceil(whole.multiParagraph.maxIntrinsicWidth).toInt(),
        ceil(whole.multiParagraph.minIntrinsicWidth).toInt(),
    )
}

/** Column widths that add up to exactly [room]: what is short is taken where there is most to wrap, what is left over is shared. */
private fun fitted(
    columns: List<ColumnSize>,
    room: Int,
): List<Int> {
    val natural = columns.sumOf { it.natural }
    val widths =
        if (natural <= room) {
            columns.map { it.natural + ((room - natural).toLong() * it.natural / natural.coerceAtLeast(1)).toInt() }
        } else {
            val least = columns.sumOf { it.word }
            val give = (natural - least).coerceAtLeast(1)
            columns.map { it.word + ((room - least).toLong() * (it.natural - it.word) / give).toInt() }
        }
    return widths.dropLast(1) + (room - widths.dropLast(1).sum())
}

@Composable
private fun Grid(
    look: TableLook,
    widths: List<Int>,
    alignments: List<ColumnAlignment>,
    modifier: Modifier,
) {
    val colors = PaiColors.current
    var tops by remember { mutableStateOf(emptyList<Int>()) }
    Layout(
        content = {
            look.header.forEachIndexed { column, text ->
                CellText(text, look.head, colors.on, alignments[column], Modifier.semantics { heading() })
            }
            look.rows.forEach { row ->
                row.forEachIndexed { column, text -> CellText(text, look.cell, colors.on, alignments[column]) }
            }
        },
        modifier =
            modifier.drawWithContent {
                tops.firstOrNull()?.let { drawRect(colors.field, size = Size(size.width, it.toFloat())) }
                drawContent()
                tops.forEach { y ->
                    drawLine(colors.hairline, Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()), 1.dp.toPx())
                }
            },
    ) { measurables, _ ->
        val lines =
            measurables.chunked(widths.size).map { line ->
                line.mapIndexed { column, item -> item.measure(Constraints.fixedWidth(widths[column])) }
            }
        val heights = lines.map { line -> line.maxOf { it.height } }
        tops = heights.runningFold(0, Int::plus).drop(1).dropLast(1)
        layout(widths.sum(), heights.sum()) {
            var y = 0
            lines.forEachIndexed { index, line ->
                var x = 0
                line.forEachIndexed { column, item ->
                    item.placeRelative(x, y)
                    x += widths[column]
                }
                y += heights[index]
            }
        }
    }
}

@Composable
private fun CellText(
    text: AnnotatedString,
    style: TextStyle,
    color: Color,
    alignment: ColumnAlignment,
    modifier: Modifier = Modifier,
) {
    val align =
        when (alignment) {
            ColumnAlignment.Start -> TextAlign.Start
            ColumnAlignment.Center -> TextAlign.Center
            ColumnAlignment.End -> TextAlign.End
        }
    ReaderText(
        text,
        style.copy(textAlign = align),
        modifier.padding(horizontal = CELL_SIDE, vertical = CELL_TOP),
        color,
    )
}

/** Fades the side behind which there is more. */
private fun Modifier.fadedEdges(
    scroll: ScrollState,
    into: Color,
): Modifier =
    drawWithContent {
        drawContent()
        val width = 32.dp.toPx()
        if (scroll.canScrollForward) fade(size.width, size.width - width, into)
        if (scroll.canScrollBackward) fade(0f, width, into)
    }

private fun DrawScope.fade(
    from: Float,
    to: Float,
    into: Color,
) = drawRect(
    Brush.horizontalGradient(listOf(into, into.copy(alpha = 0f)), startX = from, endX = to),
    topLeft = Offset(minOf(from, to), 0f),
    size = Size(kotlin.math.abs(to - from), size.height),
)
