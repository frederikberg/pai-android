package com.frederikberg.pai.newsession

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.composer.ComposerTags
import com.frederikberg.pai.kit.fixtures.FixtureScenario
import com.frederikberg.pai.transcript.TranscriptRowTags
import com.frederikberg.pai.ui.Look
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What becomes of a first message that is sent without a network. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class FirstMessageOfflineTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun waitForTag(tag: String) =
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun itStaysInSightAsksForNoSecondOneAndComesBackWhenAsked() =
        Look.entries.forEach { look ->
            RuntimeEnvironment.setQualifiers("${look.size}-${if (look.dark) "night" else "notnight"}-xhdpi")
            RuntimeEnvironment.setFontScale(look.fontScale)
            val intent =
                Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                    .putExtra(FixtureMode.EXTRA, true)
                    .putExtra(FixtureMode.STATE_EXTRA, FixtureScenario.Offline.wire)
                    .setData(Uri.parse("pai://createsession"))
            ActivityScenario.launch<MainActivity>(intent).use {
                waitForTag(ComposerTags.FIELD)
                // The app's process, and with it the draft of the look before, stays.
                compose.onNodeWithTag(ComposerTags.FIELD).performTextReplacement(WORDS)
                compose.onNodeWithTag(ComposerTags.SEND).performClick()
                waitForTag(TranscriptRowTags.TAKE_BACK)

                compose.onNode(hasText(WORDS)).assertIsDisplayed()
                compose.onNodeWithTag(ComposerTags.FIELD).performTextInput("Und zurück?")
                compose.onNodeWithTag(ComposerTags.SEND).assertIsNotEnabled()
                compose.waitForIdle()
                captureScreenRoboImage("build/outputs/roborazzi/new-session-waits-${look.name.lowercase()}.png")

                compose.onNodeWithTag(TranscriptRowTags.TAKE_BACK).performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodes(hasTestTag(ComposerTags.FIRST_MESSAGE)).fetchSemanticsNodes().isEmpty()
                }
                compose.onNodeWithTag(ComposerTags.FIELD).assertTextContains(WORDS, substring = true)
            }
        }

    private companion object {
        const val WORDS = "Wann fährt morgen früh der erste Zug nach Köln?"
    }
}
