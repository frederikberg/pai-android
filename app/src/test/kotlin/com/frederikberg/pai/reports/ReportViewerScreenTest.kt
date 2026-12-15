package com.frederikberg.pai.reports

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.reports.ReportOwnerState
import com.frederikberg.pai.openitems.AddToMessageTags
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class ReportViewerScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val said = mutableListOf<String>()

    private fun callbacks() =
        ReportViewerCallbacks(
            onBack = { said += "back" },
            onMarkRead = { said += "read" },
            onMarkUnread = { said += "unread" },
            onArchive = { said += "archive $it" },
            onDelete = { said += "delete" },
            onDismissNotice = { said += "dismiss" },
        )

    @Composable
    private fun Frame(
        header: ReportViewerHeader,
        notice: String? = null,
        bar: @Composable () -> Unit = {},
    ) = PaiTheme {
        ReportViewerScreen(header, notice, callbacks(), page = { Text("the page") }, bar = bar)
    }

    @Composable
    private fun Bar(
        state: ReportOwnerState,
        phase: AddToMessage = AddToMessage.Add(2),
        sent: Boolean = false,
        resumable: Boolean = false,
    ) = PaiTheme {
        ReportOwnerBarContent(
            state = state,
            ownerTitle = "Plan the garden",
            sent = sent,
            resumable = resumable,
            resuming = false,
            addToMessage = phase,
            onOpenSession = { said += "open session" },
            onNewSession = { said += "new session" },
            onAddToMessage = { said += "add" },
            onResume = { said += "resume" },
            onTransfer = { said += "transfer" },
            below = { Text("composer") },
        )
    }

    @Test
    fun `the frame names the report's type over its title and archives or unarchives with the corner button`() {
        compose.setContent { Frame(ReportViewerHeader("energy", "Weekly energy review", unread = true)) }
        compose.onNodeWithTag(ReportViewerTags.TYPE).assertIsDisplayed()
        compose.onNodeWithText("Weekly energy review").assertIsDisplayed()
        compose.onNodeWithTag(ReportViewerTags.ARCHIVE).performClick()
        assertEquals(listOf("archive true"), said)
    }

    @Test
    fun `in the Archive the corner button and the menu unarchive`() {
        compose.setContent { Frame(ReportViewerHeader("Session", "Compost", archived = true)) }
        compose.onNodeWithText("Unarchive").assertIsDisplayed()
        compose.onNodeWithTag(ReportViewerTags.ARCHIVE).performClick()
        compose.onNodeWithTag(ReportViewerTags.MENU).performClick()
        compose.onNodeWithTag(ReportViewerTags.MENU_ARCHIVE).performClick()
        assertEquals(listOf("archive false", "archive false"), said)
    }

    @Test
    fun `the menu marks an unread report read and a read one unread, and deleting is asked for`() {
        compose.setContent { Frame(ReportViewerHeader("Session", "Compost", unread = true)) }
        compose.onNodeWithTag(ReportViewerTags.MENU).performClick()
        compose.onNodeWithTag(ReportViewerTags.MARK_READ).performClick()
        compose.onNodeWithTag(ReportViewerTags.MENU).performClick()
        compose.onNodeWithTag(ReportViewerTags.MENU_DELETE).performClick()
        assertEquals(listOf("read", "delete"), said)
    }

    @Test
    fun `a notice can be dismissed`() {
        compose.setContent { Frame(ReportViewerHeader("Session", "Compost"), notice = "This report is read-only.") }
        compose.onNodeWithText("This report is read-only.").assertIsDisplayed()
        compose.onNodeWithTag(ReportViewerTags.NOTICE_DISMISS).performClick()
        assertEquals(listOf("dismiss"), said)
    }

    @Test
    fun `a live session's bar opens it, adds the picks and transfers, with its composer below`() {
        compose.setContent { Bar(ReportOwnerState.Live) }
        compose.onNodeWithText("Add 2 to message").assertIsDisplayed()
        compose.onNodeWithText("composer").assertIsDisplayed()
        compose.onNodeWithTag(ReportBarTags.OWNER).performClick()
        compose.onNodeWithTag(AddToMessageTags.BUTTON).performClick()
        compose.onNodeWithTag(ReportBarTags.TRANSFER).performClick()
        assertEquals(listOf("open session", "add", "transfer"), said)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/report_bar_live.png")
    }

    @Test
    fun `after a send the bar says so`() {
        compose.setContent { Bar(ReportOwnerState.Live, phase = AddToMessage.InMessage, sent = true) }
        compose.onNodeWithText("Sent ✓ · open session").assertIsDisplayed()
    }

    @Test
    fun `a closed session offers Resume in place of Add to message`() {
        compose.setContent { Bar(ReportOwnerState.Closed, resumable = true) }
        compose.onNodeWithTag(ReportBarTags.RESUME).performClick()
        compose.onNodeWithTag(AddToMessageTags.BUTTON).assertDoesNotExist()
        assertEquals(listOf("resume"), said)
    }

    @Test
    fun `with nobody owning it the bar says so, greys Add to message and offers Assign`() {
        compose.setContent { Bar(ReportOwnerState.Nobody, phase = AddToMessage.Disabled) }
        compose.onNodeWithTag(ReportBarTags.NO_SESSION).assertIsDisplayed()
        compose.onNodeWithTag(AddToMessageTags.BUTTON).assertIsNotEnabled()
        compose.onNodeWithText("Assign").assertIsDisplayed()
    }

    @Test
    fun `the slot's bar opens the New Session screen`() {
        compose.setContent { Bar(ReportOwnerState.Slot) }
        compose.onNodeWithTag(ReportBarTags.OWNER).performClick()
        assertEquals(listOf("new session"), said)
    }
}
