package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.flow.first

/**
 * Moving the rows of a [LazyListState] by their handles. The list's items carry keys; [canMove] says over which of them
 * a dragged one may go (a heading: no), [onMove] puts the item with the first key where the one with the second is, at
 * once, in the list the rows are drawn from. [onDropped] is the moment to save.
 */
@Stable
class ReorderState internal constructor(
    val list: LazyListState,
    private val canMove: (from: Any, over: Any) -> Boolean,
    private val onMove: (from: Any, over: Any) -> Unit,
    private val onDropped: () -> Unit,
) {
    var dragged by mutableStateOf<Any?>(null)
        private set

    /** Where the finger wants the dragged row's top edge, from the list's top edge. */
    private var wantedTop by mutableFloatStateOf(0f)

    private fun item(key: Any?): LazyListItemInfo? = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    internal fun shift(key: Any): Float = if (key == dragged) item(key)?.let { wantedTop - it.offset } ?: 0f else 0f

    internal fun start(key: Any) {
        val item = item(key) ?: return
        wantedTop = item.offset.toFloat()
        dragged = key
    }

    internal fun drag(by: Float) {
        wantedTop += by
        settle()
    }

    internal fun drop() {
        if (dragged == null) return
        dragged = null
        onDropped()
    }

    /** One place up or down without dragging, for whoever cannot. */
    internal fun step(
        key: Any,
        down: Boolean,
    ): Boolean {
        val rows = list.layoutInfo.visibleItemsInfo
        val at = rows.indexOfFirst { it.key == key }
        val over = rows.getOrNull(if (down) at + 1 else at - 1)?.key
        if (at < 0 || over == null || !canMove(key, over)) return false
        onMove(key, over)
        onDropped()
        return true
    }

    private fun settle() {
        val key = dragged ?: return
        val item = item(key) ?: return
        val middle = wantedTop + item.size / 2
        val over =
            list.layoutInfo.visibleItemsInfo.firstOrNull {
                it.key != key && middle >= it.offset && middle < it.offset + it.size && passes(item, it, middle)
            } ?: return
        if (canMove(key, over.key)) onMove(key, over.key)
    }

    /** A taller neighbour is passed only past its middle, or the two would swap back and forth. */
    private fun passes(
        item: LazyListItemInfo,
        over: LazyListItemInfo,
        middle: Float,
    ): Boolean {
        val centre = over.offset + over.size / 2f
        return if (over.index > item.index) middle > centre - over.size / 4f else middle < centre + over.size / 4f
    }

    /** Scrolls the list while the row is held at its top or bottom edge. */
    internal suspend fun scrollAtEdges() {
        while (true) {
            snapshotFlow { edgeSpeed() }.first { it != 0f }
            withFrameNanos { }
            val by = edgeSpeed()
            if (by != 0f && list.scrollBy(by) == 0f) snapshotFlow { edgeSpeed() }.first { it != by }
            settle()
        }
    }

    private fun edgeSpeed(): Float {
        val item = item(dragged) ?: return 0f
        val view = list.layoutInfo
        val above = view.viewportStartOffset - wantedTop
        val below = wantedTop + item.size - view.viewportEndOffset
        return when {
            above > 0 -> -(above / 6).coerceIn(2f, 24f)
            below > 0 -> (below / 6).coerceIn(2f, 24f)
            else -> 0f
        }
    }
}

@Composable
fun rememberReorderState(
    list: LazyListState,
    canMove: (from: Any, over: Any) -> Boolean = { _, _ -> true },
    onDropped: () -> Unit = {},
    onMove: (from: Any, over: Any) -> Unit,
): ReorderState {
    val allowed by rememberUpdatedState(canMove)
    val move by rememberUpdatedState(onMove)
    val dropped by rememberUpdatedState(onDropped)
    val state =
        remember(list) { ReorderState(list, { a, b -> allowed(a, b) }, { a, b -> move(a, b) }, { dropped() }) }
    LaunchedEffect(state) { state.scrollAtEdges() }
    return state
}

/** On the row of [key]: it follows the finger while it is dragged. */
fun Modifier.reorderable(
    state: ReorderState,
    key: Any,
): Modifier =
    zIndex(if (state.dragged == key) 1f else 0f).graphicsLayer {
        translationY = state.shift(key)
        if (state.dragged == key) shadowElevation = 6.dp.toPx()
    }

/** The handle at the end of the row of [key]. A screen reader moves the row up and down instead of dragging. */
@Composable
fun ReorderHandle(
    state: ReorderState,
    key: Any,
    name: String,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.kit_reorder, name)
    val up = stringResource(R.string.kit_move_up)
    val down = stringResource(R.string.kit_move_down)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(48.dp)
                .semantics {
                    contentDescription = label
                    customActions =
                        listOf(
                            CustomAccessibilityAction(up) { state.step(key, down = false) },
                            CustomAccessibilityAction(down) { state.step(key, down = true) },
                        )
                }.pointerInput(state, key) {
                    detectDragGestures(
                        onDragStart = { state.start(key) },
                        onDragEnd = state::drop,
                        onDragCancel = state::drop,
                    ) { change, by ->
                        change.consume()
                        state.drag(by.y)
                    }
                },
    ) { PaiIcon(PaiIcons.dragHandle, null, tint = PaiColors.current.on3) }
}
