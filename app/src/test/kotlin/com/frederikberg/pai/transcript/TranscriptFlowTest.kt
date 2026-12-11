package com.frederikberg.pai.transcript

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.attachments.FileViewerTags
import com.frederikberg.pai.kit.fixtures.Fixtures
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The open session on canned data, the way a person reaches it: a link, a file, Back. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class TranscriptFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun launch(link: String): ActivityScenario<MainActivity> {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                .putExtra(FixtureMode.EXTRA, true)
                .setData(Uri.parse(link))
        return ActivityScenario.launch(intent)
    }

    private fun waitFor(tag: String) =
        compose.waitUntil(
            timeoutMillis = 10_000,
        ) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun aLinkToAMessageLandsOnItMarked() {
        launch("pai:///session/${Fixtures.SESSION_HOME}?m=103").use {
            waitFor(TranscriptRowTags.MARKED)
            compose.onNodeWithTag(TranscriptRowTags.MARKED).assertIsDisplayed()
        }
    }

    @Test
    fun theReadersPlaceSurvivesOpeningAFileAndComingBack() {
        launch("pai://session/${Fixtures.SESSION_HOME}").use { scenario ->
            waitFor(TranscriptListTags.LIST)
            compose.onNodeWithTag(TranscriptListTags.LIST).performScrollToNode(hasText("notes.pdf"))
            compose.waitForIdle()
            compose.onNodeWithText("notes.pdf").performClick()
            waitFor(FileViewerTags.OPEN)

            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitFor(TranscriptListTags.LIST)
            compose.waitForIdle()

            compose.onNodeWithText("notes.pdf").assertIsDisplayed()
        }
    }
}
