package com.frederikberg.pai.transcript

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints

/**
 * A body shown up to [maxHeightPx] with a [trailer] ("Show more") under it when anything is hidden.
 * Whether the bound bit is answered once, here, from the laid-out height and the source slice ([cut]),
 * and the same answer both clips the body and places the trailer: a row cannot claim less height than
 * it draws, and nothing is hidden without the way to it.
 */
@Composable
fun BoundedBox(
    maxHeightPx: Int,
    cut: Boolean,
    modifier: Modifier = Modifier,
    trailer: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Layout(
        contents = listOf(content, trailer),
        modifier = modifier.clipToBounds(),
    ) { (contentMeasurables, trailerMeasurables), constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val body = contentMeasurables.map { it.measure(loose) }
        val bodyHeight = body.maxOfOrNull { it.height } ?: 0
        val bounded = cut || bodyHeight > maxHeightPx
        val shownHeight = minOf(bodyHeight, maxHeightPx)
        val tail = if (bounded) trailerMeasurables.map { it.measure(loose) } else emptyList()
        val tailHeight = tail.maxOfOrNull { it.height } ?: 0
        val width =
            maxOf(
                body.maxOfOrNull {
                    it.width
                } ?: 0,
                tail.maxOfOrNull { it.width } ?: 0,
            ).coerceIn(constraints.minWidth, constraints.maxWidth)
        layout(width, shownHeight + tailHeight) {
            val visible = shownHeight.toFloat()
            body.forEach {
                it.placeWithLayer(0, 0) {
                    clip = true
                    shape = GenericShape { size, _ -> addRect(Rect(0f, 0f, size.width, visible)) }
                }
            }
            tail.forEach { it.place(0, shownHeight) }
        }
    }
}
