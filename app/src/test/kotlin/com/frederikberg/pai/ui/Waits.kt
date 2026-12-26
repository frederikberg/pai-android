package com.frederikberg.pai.ui

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule

private const val TIMEOUT_MS = 10_000L

/** Waits until something matches [matcher], for a test that walks the running app over the sample server. */
fun ComposeTestRule.waitFor(matcher: SemanticsMatcher) =
    waitUntil(TIMEOUT_MS) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }

fun ComposeTestRule.waitForTag(tag: String) = waitFor(hasTestTag(tag))

fun ComposeTestRule.waitForGone(tag: String) =
    waitUntil(TIMEOUT_MS) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty() }

fun ComposeTestRule.waitForText(text: String) = waitFor(hasText(text))
