package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/** What a group stands on: a [Card] on a screen, a [Field] on the card colour of a sheet. */
enum class PaiTone { Card, Field }

/** The tone a container takes where it stands; a sheet changes it for everything inside. */
internal val LocalPaiTone = compositionLocalOf { PaiTone.Card }

/** True inside a filled field, where a chip in the field's own colour would not be seen. */
internal val LocalInField = compositionLocalOf { false }

/** A rounded container of [rows] with a hairline between each two. */
@Composable
fun PaiGroup(
    modifier: Modifier = Modifier,
    tone: PaiTone = LocalPaiTone.current,
    rows: @Composable () -> Unit,
) {
    val line = PaiColors.current.hairline
    var edges by remember { mutableStateOf(emptyList<Int>()) }
    Layout(
        content = rows,
        modifier =
            modifier
                .fillMaxWidth()
                .clip(PaiShapes.card)
                .background(tone.color())
                .drawWithContent {
                    drawContent()
                    edges.forEach { y ->
                        drawLine(line, Offset(0f, y.toFloat()), Offset(size.width, y.toFloat()), 1.dp.toPx())
                    }
                },
    ) { measurables, constraints ->
        val rowsMeasured = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val tops = ArrayList<Int>()
        var y = 0
        rowsMeasured.forEach {
            tops.add(y)
            y += it.height
        }
        // A row that is folded away (height 0) brings no line of its own.
        edges =
            rowsMeasured.indices
                .filter { rowsMeasured[it].height > 0 }
                .map { tops[it] }
                .drop(1)
        layout(constraints.maxWidth, y.coerceAtLeast(constraints.minHeight)) {
            rowsMeasured.forEachIndexed { index, row -> row.placeRelative(0, tops[index]) }
        }
    }
}

@Composable
internal fun PaiTone.color() =
    when (this) {
        PaiTone.Card -> PaiColors.current.card
        PaiTone.Field -> PaiColors.current.field
    }

/** One filled container of its own (an alarm, the weather, a person). Its content brings its own padding. */
@Composable
fun PaiCard(
    modifier: Modifier = Modifier,
    tone: PaiTone = LocalPaiTone.current,
    shape: Shape = PaiShapes.card,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxWidth().clip(shape).background(tone.color())) { content() }
}

/**
 * The name of the group or the rows under it; [trailing] stands at the right ("2 of 6", a button). [inset] is the room
 * at both ends: 4 dp inside a column that has the screen's margins already.
 */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    inset: Dp = 20.dp,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = inset, end = inset, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = PaiType.label,
            color = PaiColors.current.on2,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing?.invoke()
    }
}

/** The hairline over a row that stands on the screen background: `Modifier.hairlineAbove(index > 0)`. */
@Composable
fun Modifier.hairlineAbove(shown: Boolean = true): Modifier {
    val color = PaiColors.current.hairline
    return if (!shown) {
        this
    } else {
        drawWithContent {
            drawContent()
            drawLine(color, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
        }
    }
}
