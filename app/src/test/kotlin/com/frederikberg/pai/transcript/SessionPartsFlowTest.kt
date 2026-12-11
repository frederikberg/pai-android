package com.frederikberg.pai.transcript

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.openitems.InlineItemTags
import com.frederikberg.pai.openitems.PinTags
import com.frederikberg.pai.subagents.SubagentBarTags
import com.frederikberg.pai.subagents.SubagentListTags
import com.frederikberg.pai.terminal.TerminalTags
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** An open session on canned data hosts the pieces other screens draw: items, subagents, the terminal. */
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

    @Test
    fun aReplysDecisionBlockDrawsItsCardAndTheSessionPinShows() {
        open(Fixtures.SESSION_HOME).use {
            waitFor(PinTags.PIN)
            // The card the server made from the block: found by the reply's id, so not the block as plain text.
            waitFor("open-item-D1")
            compose.onAllNodesWithTag(InlineItemTags.BLOCK).fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        }
    }

    @Test
    fun aSubagentSessionHasItsBarInPlaceOfTheComposer() {
        open(Fixtures.SESSION_SUBAGENT).use {
            waitFor(SubagentBarTags.BAR)
        }
    }

    @Test
    fun theMenuLeadsToTheTerminal() {
        open(Fixtures.SESSION_HOME).use {
            waitFor(TranscriptTags.MENU)
            compose.onNodeWithTag(TranscriptTags.MENU).performClick()
            compose.onNodeWithTag(TranscriptTags.OPEN_TERMINAL).performClick()
            waitFor(TerminalTags.STATUS)
        }
    }

    @Test
    fun theMenuLeadsToTheSubagentsASessionStarted() {
        open(Fixtures.SESSION_HOME).use {
            waitFor(TranscriptTags.MENU)
            compose.onNodeWithTag(TranscriptTags.MENU).performClick()
            compose.onNodeWithTag(TranscriptTags.SUBAGENTS).performClick()
            waitFor(SubagentListTags.LIST)
        }
    }
}
