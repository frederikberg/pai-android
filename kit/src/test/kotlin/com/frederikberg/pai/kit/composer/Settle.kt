package com.frederikberg.pai.kit.composer

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent

/**
 * Runs what the stores started, retries and debounces included. The stores run in `backgroundScope`,
 * which `advanceUntilIdle` does not wait for, so time is moved on by hand.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.settle() {
    advanceTimeBy(SETTLE_MS)
    runCurrent()
}

private const val SETTLE_MS = 120_000L
