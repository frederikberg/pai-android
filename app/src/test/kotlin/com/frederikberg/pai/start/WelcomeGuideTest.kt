package com.frederikberg.pai.start

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.HelpDocument
import com.frederikberg.pai.kit.fixtures.SettingsFixtures
import com.frederikberg.pai.ui.Look
import com.frederikberg.pai.ui.recordScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WelcomeGuideTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val steps = ContractJson.decodeFromString(HelpDocument.serializer(), SettingsFixtures.HELP).guide
    private var done = 0

    @Test
    fun theFirstPageGreetsAndSkipEndsTheGuide() {
        compose.recordScreen("welcome-first") { WelcomeGuide(steps) { done++ } }
        compose.recordScreen(
            "welcome-skip",
            looks = listOf(Look.Light),
            prepare = { onNodeWithTag(WelcomeGuideTags.SKIP).performClick() },
        ) { WelcomeGuide(steps) { done++ } }
        assertEquals(1, done)
    }

    @Test
    fun aPageShowsItsEntries() {
        compose.recordScreen("welcome-states", prepare = { next(2) }) { WelcomeGuide(steps) { done++ } }
    }

    @Test
    fun theLastPageStarts() {
        compose.recordScreen(
            "welcome-last",
            prepare = {
                next(steps.size - 1)
                onNodeWithText(steps.last().title).assertIsDisplayed()
                assertEquals(0, done)
            },
        ) { WelcomeGuide(steps) { done++ } }
    }

    private fun ComposeTestRule.next(times: Int) =
        repeat(times) {
            onNodeWithTag(WelcomeGuideTags.NEXT).performClick()
            waitForIdle()
        }
}
