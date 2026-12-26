package com.frederikberg.pai.transcript

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h400dp-xxhdpi")
class GuestMistralBannerTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(
        until: Instant?,
        switchable: Boolean = true,
    ) = compose.setContent {
        PaiTheme {
            UsedUpBanner(until, if (switchable) ({ calls += "switch" }) else null)
        }
    }

    @Test
    fun theBannerNamesWhenItRefillsAndOffersTheWayToClaude() {
        show(Instant.parse("2026-12-30T09:00:00Z"))

        compose.onNodeWithTag(GuestMistralBannerTags.BANNER).assertExists()
        compose.onNodeWithText("Switch to Claude").performClick()
        assertEquals(listOf("switch"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/guest-mistral-banner.png")
    }

    @Test
    fun withoutAClaudeModelToGoToTheBannerOffersNothingToTap() {
        show(null, switchable = false)

        compose.onNodeWithTag(GuestMistralBannerTags.BANNER).assertExists()
        compose.onNodeWithText("Switch to Claude").assertDoesNotExist()
    }
}
