package com.frederikberg.pai.ui

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

/** How long the offset of a swiped row stays unchanged before it counts as at rest. */
private const val AT_REST_MS = 60L

/**
 * Reports each completed swipe of a row to [onSwiped] with the direction it settled in, then slides
 * the row back where it was: a swipe here is an action on the row, never a removal of it.
 *
 * The slide back waits for the slide out to come to rest. Asked while that still runs, it never gets
 * to run, and the row stays covered by its swipe background. The collector (instead of an effect keyed
 * on the settled value) is not restarted by the value changing again on the way back.
 */
@OptIn(ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun SwipeToDismissBoxState.SlideBackAfterSwipe(onSwiped: (SwipeToDismissBoxValue) -> Unit) {
    val report by rememberUpdatedState(onSwiped)
    LaunchedEffect(this) {
        snapshotFlow { currentValue }.filter { it != SwipeToDismissBoxValue.Settled }.collect { direction ->
            report(direction)
            snapshotFlow { requireOffset() }.debounce(AT_REST_MS).first()
            reset()
        }
    }
}
