package com.frederikberg.pai.feedback

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.sessions.SessionsTags
import com.frederikberg.pai.transcript.TranscriptTags
import com.frederikberg.pai.ui.waitFor
import com.frederikberg.pai.ui.waitForTag
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A report begun in a conversation's menu leads back to the conversation, not into the menu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ReportFromSheetTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun sendingItReturnsToTheConversation() {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                .putExtra(FixtureMode.EXTRA, true)
                .setData(Uri.parse("pai://session/${Fixtures.SESSION_HOME}"))
        ActivityScenario.launch<MainActivity>(intent).use {
            compose.waitForTag(TranscriptTags.TITLE)
            compose.onNodeWithTag(TranscriptTags.TITLE).performClick()
            compose.waitForTag(SessionsTags.ACTION_DELETE)
            compose.onNodeWithText("Report a problem").performScrollTo().performClick()
            compose.waitForTag(ReportTags.FIELD)
            compose.onNodeWithTag(ReportTags.FIELD).performTextInput("Die Antwort bricht mitten im Satz ab.")
            compose.onNodeWithTag(ReportTags.SEND).performClick()

            compose.waitFor(hasText("Report sent", substring = true))
            compose.waitForTag(TranscriptTags.TITLE)
            compose.onNodeWithTag(SessionsTags.ACTION_DELETE).assertDoesNotExist()
        }
    }
}
