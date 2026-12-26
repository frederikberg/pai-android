package com.frederikberg.pai.transcript

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.openitems.InlineItemTags
import com.frederikberg.pai.openitems.PinTags
import com.frederikberg.pai.subagents.SubagentBarTags
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** An open session on canned data hosts the pieces other screens draw: items and subagents. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class SessionPartsFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun open(sessionId: String): ActivityScenario<MainActivity> {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                .putExtra(FixtureMode.EXTRA, true)
                .setData(Uri.parse("pai://session/$sessionId"))
        return ActivityScenario.launch(intent)
    }

    private fun waitFor(tag: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        }

    private fun waitForNone(tag: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty()
        }

    @Test
    fun aReplysDecisionBlockDrawsItsCardAndTheLineAboveShowsOnlyWithTheCardOutOfSight() {
        open(Fixtures.SESSION_HOME).use {
            // The card the server made from the block: found by the reply's id, so not the block as plain text.
            waitFor("open-item-D1")
            compose.onAllNodesWithTag(InlineItemTags.BLOCK).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
            waitForNone(PinTags.PIN)

            compose.onNodeWithTag(TranscriptListTags.LIST).performTouchInput { repeat(4) { swipeDown() } }
            waitForNone("open-item-D1")
            waitFor(PinTags.PIN)
        }
    }

    @Test
    fun aSubagentSessionHasItsBarInPlaceOfTheComposer() {
        open(Fixtures.SESSION_SUBAGENT).use {
            waitFor(SubagentBarTags.BAR)
        }
    }
}
