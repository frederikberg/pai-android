package com.frederikberg.pai.transcript

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.transcript.Landing
import com.frederikberg.pai.kit.transcript.LandingTarget
import com.frederikberg.pai.kit.transcript.RowPosition
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptState
import kotlinx.coroutines.flow.distinctUntilChanged
import java.util.concurrent.atomic.AtomicBoolean

object TranscriptListTags {
    const val LIST = "transcript-list"
    const val OLDER = "transcript-older"
}

/** What the list tells the store about the reader. */
class ListCallbacks(
    val readerBeganMoving: () -> Unit,
    val readerStoppedMoving: () -> Unit,
    val appWillScroll: () -> Unit,
    val scrolled: (atEnd: Boolean) -> Unit,
    val reportPosition: (RowPosition, RowPosition?) -> Unit,
    val landed: () -> Unit,
    val loadOlder: () -> Unit,
    val loadNewer: () -> Unit,
)

/** Rows from the top this close are where an older page is read, a screen or two before the reader gets there. */
private const val PREFETCH_ROWS = 12

/**
 * The transcript list. Rows are keyed by their stable keys, so the list holds the reader's place by
 * identity when a page is joined above or a row changes height. Every write the app makes to the
 * position is one immediate scroll announced to the store first, so the follow latch never mistakes
 * it for the reader; every other scroll, however it was started, is the reader's and moves the latch.
 */
@Composable
fun TranscriptList(
    state: TranscriptState,
    listState: LazyListState,
    callbacks: ListCallbacks,
    context: RowContext,
    modifier: Modifier = Modifier,
) {
    val rows = state.rows
    val current by rememberUpdatedState(state)
    val leadPx = with(LocalDensity.current) { 48.dp.roundToPx() }

    // True while one of the app's own position writes runs; any other scroll in progress is the reader's,
    // whatever moved it: a drag, a fling, a screen reader's scroll action, a key or a mouse wheel.
    val appScrolling = remember { AtomicBoolean(false) }

    suspend fun appScroll(write: suspend () -> Unit) {
        callbacks.appWillScroll()
        appScrolling.set(true)
        try {
            write()
        } finally {
            appScrolling.set(false)
        }
    }

    // Each landing is applied once: where an open, a jump or a search hit puts the list.
    // The landing applied last. Following waits for it: a second scroll started meanwhile would cut the
    // landing's own scroll off half way.
    var applied by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.landing?.serial) {
        val landing = current.landing ?: return@LaunchedEffect
        appScroll { land(listState, current, landing, leadPx) }
        applied = landing.serial
        callbacks.landed()
    }

    // Following: new rows, or a request for the end, keep the end in view.
    LaunchedEffect(rows.size, rows.lastOrNull()?.key, state.following, state.endRequest, applied) {
        if (!current.following || current.rows.isEmpty() || current.landing?.serial != applied) return@LaunchedEffect
        appScroll { toEnd(listState, listIndex(current, current.rows.lastIndex)) }
    }

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) callbacks.readerBeganMoving()
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.distinctUntilChanged().collect { moving ->
            if (!moving) {
                callbacks.readerStoppedMoving()
            } else if (!appScrolling.get()) {
                callbacks.readerBeganMoving()
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            Triple(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, listState.canScrollForward)
        }.collect { (first, _, canForward) ->
            callbacks.scrolled(!canForward)
            position(listState)?.let { (top, lastSeen) ->
                callbacks.reportPosition(top, lastSeen.takeIf { !canForward })
            }
            if (first < PREFETCH_ROWS && current.hasOlder && !current.loadingOlder) callbacks.loadOlder()
            val last =
                listState.layoutInfo.visibleItemsInfo
                    .lastOrNull()
                    ?.index ?: 0
            if (last > current.rows.size - PREFETCH_ROWS &&
                current.hasNewer &&
                !current.loadingNewer
            ) {
                callbacks.loadNewer()
            }
        }
    }

    Box(modifier) {
        LazyColumn(state = listState, modifier = Modifier.testTag(TranscriptListTags.LIST)) {
            if (state.hasOlder || state.olderFailed) {
                item(key = "older") {
                    Box(
                        Modifier.fillMaxWidth().padding(8.dp).testTag(TranscriptListTags.OLDER),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.olderFailed) {
                            TextButton(
                                onClick = callbacks.loadOlder,
                            ) { Text(stringResource(R.string.transcript_older_failed)) }
                        } else {
                            Text(
                                stringResource(R.string.transcript_older_loading),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(rows, key = { it.key }, contentType = { it::class }) { row -> TranscriptRowView(row, context) }
        }
    }
}

/** The list index of row [rowIndex]: the older-page row above the transcript, when shown, comes first. */
fun listIndex(
    state: TranscriptState,
    rowIndex: Int,
): Int = rowIndex + if (state.hasOlder || state.olderFailed) 1 else 0

/** Where a list opened at [landing] starts, before anything is laid out, so its first frame is already the landing. */
fun initialIndex(
    state: TranscriptState,
    landing: Landing,
): Int {
    val at = state.rows.indexOfFirst { it.key == landing.rowKey }
    return listIndex(state, if (at >= 0) at else state.rows.lastIndex.coerceAtLeast(0))
}

private suspend fun land(
    listState: LazyListState,
    state: TranscriptState,
    landing: Landing,
    leadPx: Int,
) {
    val total = listIndex(state, state.rows.size)

    fun at(key: String?): Int? =
        state.rows.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let {
            listIndex(
                state,
                it,
            )
        }
    when (val target = landing.target) {
        LandingTarget.End -> toEnd(listState, total - 1)
        is LandingTarget.Message -> {
            val index = at(landing.rowKey) ?: return toEnd(listState, total - 1)
            listState.scrollToItem(index, (-target.offsetPx).coerceAtLeast(0))
        }
        is LandingTarget.Target -> {
            val index = at(landing.rowKey) ?: return toEnd(listState, total - 1)
            listState.scrollToItem(index)
            listState.scrollBy(-leadPx.toFloat())
        }
        is LandingTarget.LastSeen -> {
            val index = at(landing.rowKey) ?: return toEnd(listState, total - 1)
            listState.scrollToItem(index)
            withFrameNanos { }
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index } ?: return
            val viewportEnd = listState.layoutInfo.viewportEndOffset
            listState.scrollBy((info.offset + info.size - viewportEnd).toFloat())
        }
    }
}

private suspend fun toEnd(
    listState: LazyListState,
    lastIndex: Int,
) {
    if (lastIndex < 0) return
    listState.scrollToItem(lastIndex)

    // The last row is now at the top; what of it lies below the viewport is scrolled into view.
    fun last() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == lastIndex }
    // Before the list's first layout there is nothing to read yet.
    val info = last() ?: withFrameNanos { }.let { last() } ?: return
    val below = info.offset + info.size - listState.layoutInfo.viewportEndOffset
    if (below > 0) listState.scrollBy(below.toFloat())
}

/** The message at the top of the viewport, and the newest message on screen. */
private fun position(listState: LazyListState): Pair<RowPosition, RowPosition>? {
    val visible = listState.layoutInfo.visibleItemsInfo
    val top =
        visible.firstNotNullOfOrNull { info ->
            val key = info.key as? String ?: return@firstNotNullOfOrNull null
            TranscriptRow.messageIdOf(key)?.let { RowPosition(it, info.offset, key) }
        } ?: return null
    val last =
        visible.lastOrNull { (it.key as? String)?.let(TranscriptRow::messageIdOf) != null }?.let { info ->
            val key = info.key as String
            RowPosition(TranscriptRow.messageIdOf(key)!!, info.offset, key)
        } ?: top
    return top to last
}
