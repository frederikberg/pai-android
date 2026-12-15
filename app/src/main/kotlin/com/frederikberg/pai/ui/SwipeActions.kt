package com.frederikberg.pai.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.filter

/**
 * Reports each completed swipe of a row to [onSwiped] with the direction it settled in, then slides
 * the row back where it was: a swipe here is an action on the row, never a removal of it.
 *
 * The state reports a direction as soon as the row passes its threshold, while the finger is still
 * down, and refuses to slide back until the finger has lifted: the refusal is a cancellation thrown
 * to the caller of [SwipeToDismissBoxState.reset]. That is retried frame by frame, and given up when
 * the person drags back before lifting. Asked once, as a plain effect would, the slide back is
 * refused, the effect ends and the row stays covered by its swipe background. The action runs once
 * the row is back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDismissBoxState.SlideBackAfterSwipe(onSwiped: (SwipeToDismissBoxValue) -> Unit) {
    val report by rememberUpdatedState(onSwiped)
    LaunchedEffect(this) {
        snapshotFlow { currentValue }.filter { it != SwipeToDismissBoxValue.Settled }.collect { direction ->
            while (currentValue == direction) {
                try {
                    reset()
                    report(direction)
                    break
                } catch (e: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    withFrameNanos { }
                }
            }
        }
    }
}
