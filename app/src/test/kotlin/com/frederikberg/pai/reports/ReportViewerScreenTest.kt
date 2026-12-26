package com.frederikberg.pai.reports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.reports.ReportOwnerState
import com.frederikberg.pai.openitems.AddToMessageTags
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
            onMove = { said += "move" },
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
        owner: String = "Plan the garden",
        note: String? = null,
    ) = PaiTheme {
        ReportOwnerBarContent(
            state = state,
            ownerTitle = owner,
            note = note,
            sent = sent,
            resumable = resumable,
            resuming = false,
            addToMessage = phase,
            onOpenSession = { said += "open session" },
            onNewSession = { said += "new session" },
            onAddToMessage = { said += "add" },
            onResume = { said += "resume" },
            onMove = { said += "move" },
            others = 2,
            onOptions = { said += "options" },
            onTakeOff = { said += "take off" },
            below = { Text("composer") },
        )
    }

    @Test
    fun `the frame names the report's type under its title and archives with the bar's button`() {
        compose.setContent { Frame(ReportViewerHeader("energy", "Weekly energy review", unread = true)) }
        compose.onNodeWithTag(ReportViewerTags.TYPE, useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Weekly energy review").assertIsDisplayed()
        compose.onNodeWithTag(ReportViewerTags.ARCHIVE).performClick()
        assertEquals(listOf("archive true"), said)
    }

    @Test
    fun `an archived report's button takes it back`() {
        compose.setContent { Frame(ReportViewerHeader("Session", "Compost", archived = true)) }
        compose.onNodeWithContentDescription("Unarchive").performClick()
        compose.onNodeWithTag(ReportViewerTags.MENU).performClick()
        compose.onNodeWithTag(ReportViewerTags.MENU_MOVE).performClick()
        assertEquals(listOf("archive false", "move"), said)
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
        compose.onNodeWithText("Dismiss").performClick()
        assertEquals(listOf("dismiss"), said)
    }

    @Test
    fun `a live session's bar opens it and adds the picks, with its composer below`() {
        compose.setContent { Bar(ReportOwnerState.Live) }
        compose.onNodeWithText("Add 2 to message").assertIsDisplayed()
        compose.onNodeWithText("composer").assertIsDisplayed()
        compose.onNodeWithTag(ReportBarTags.OWNER).performClick()
        compose.onNodeWithTag(AddToMessageTags.BUTTON).performClick()
        assertEquals(listOf("open session", "add"), said)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/report_bar_live.png")
    }

    @Test
    fun `after a send the bar says so`() {
        compose.setContent { Bar(ReportOwnerState.Live, phase = AddToMessage.InMessage, sent = true) }
        compose.onNodeWithText("Sent ✓ · open session").assertIsDisplayed()
    }

    @Test
    fun `a closed session offers Resume, a new session and Move to`() {
        compose.setContent { Bar(ReportOwnerState.Closed, resumable = true) }
        compose.onNodeWithTag(ReportBarTags.RESUME).performClick()
        compose.onNodeWithTag(ReportBarTags.NEW_SESSION).performClick()
        compose.onNodeWithTag(ReportBarTags.MOVE).performClick()
        compose.onNodeWithTag(AddToMessageTags.BUTTON).assertDoesNotExist()
        assertEquals(listOf("resume", "new session", "move"), said)
    }

    @Test
    fun `a report in no session says so and can be moved`() {
        compose.setContent { Bar(ReportOwnerState.Nobody, phase = AddToMessage.Disabled) }
        compose.onNodeWithText("In no session").assertIsDisplayed()
        compose.onNodeWithTag(AddToMessageTags.BUTTON).assertDoesNotExist()
        compose.onNodeWithTag(ReportBarTags.MOVE).performClick()
        assertEquals(listOf("move"), said)
    }

    @Test
    fun `the report in the message is taken off with one tap, and the others are named`() {
        compose.setContent { Bar(ReportOwnerState.Slot) }
        compose.onNodeWithText("New session with this report").assertIsDisplayed()
        compose.onNodeWithTag(ReportBarTags.OPTIONS).performClick()
        compose.onNodeWithText("and 2 more").performClick()
        compose.onNodeWithTag(ReportBarTags.TAKE_OFF).performClick()
        assertEquals(listOf("options", "options", "take off"), said)
    }

    @Test
    fun `on a narrow phone each line of the bar starts at one edge and its buttons share a line`() {
        compose.setContent {
            Box(Modifier.width(360.dp)) {
                Bar(
                    ReportOwnerState.Closed,
                    resumable = true,
                    owner = "Widerspruch gegen den Grundsteuerbescheid der Gemeinde",
                    note = "This session is closed. Send your 2 answers to a new one, or resume it.",
                )
            }
        }
        val owner = compose.onNodeWithTag(ReportBarTags.OWNER).getUnclippedBoundsInRoot()
        val line = compose.onNodeWithTag(ReportBarTags.CLOSED_LINE).getUnclippedBoundsInRoot()
        val move = compose.onNodeWithTag(ReportBarTags.MOVE).getUnclippedBoundsInRoot()
        val resume = compose.onNodeWithTag(ReportBarTags.RESUME).getUnclippedBoundsInRoot()
        val new = compose.onNodeWithTag(ReportBarTags.NEW_SESSION).getUnclippedBoundsInRoot()
        assertEquals(owner.left, line.left)
        assertTrue("a long name leaves Move to its place", owner.right <= move.left && move.right <= 360.dp)
        assertTrue(
            "the sentence stands between where it is and what to do",
            owner.bottom <= line.top && line.bottom <= new.top,
        )
        assertEquals(resume.top, new.top)
        assertTrue(resume.right <= new.left)
    }
}
