package com.frederikberg.pai.transcript

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import com.frederikberg.pai.contract.Blocker
import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.BlockerOption
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.kit.composer.PendingState
import com.frederikberg.pai.kit.transcript.ActivityStep
import com.frederikberg.pai.kit.transcript.ActivitySummary
import com.frederikberg.pai.kit.transcript.Bounded
import com.frederikberg.pai.kit.transcript.DeliveryProblem
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.StepKind
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptState
import com.frederikberg.pai.ui.markdown.MarkdownTableTags
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class TranscriptScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val rows = ConversationParts.rows(ConversationParts.trip)

    private fun show(
        state: TranscriptState = ConversationParts.state(rows),
        header: SessionHeader = ConversationParts.header(),
        moved: Moved? = null,
        delivery: DeliveryProblem? = null,
    ) = compose.setContent {
        PaiTheme {
            TranscriptScreen(
                title = "Plan the garden",
                state = state,
                header = header,
                moved = moved,
                delivery = delivery,
                listState = LazyListState(),
                list = ConversationParts.list { calls += it },
                rows = ConversationParts.rowContext { calls += it },
                actions = ConversationParts.actions { calls += it },
                slots = TranscriptSlots(),
            )
        }
    }

    private val blocked =
        ConversationParts.header().copy(
            state = SessionState.Blocked,
            blocker =
                Blocker(
                    BlockerKind.PermissionPrompt,
                    "Allow editing plan.md?",
                    listOf(BlockerOption("1", "Yes"), BlockerOption("2", "No")),
                ),
        )

    @Test
    fun aSentMessageSaysWhenUnlessTheTimeStandsRightAboveIt() {
        fun sent(
            id: Long,
            at: String,
        ) = Message(id, "s1", MessageType.User, timestamp = "2026-11-20T$at+00:00", content = "Message $id")
        show(ConversationParts.state(ConversationParts.rows(listOf(sent(1, "17:00:00"), sent(2, "17:02:00")))))
        compose.onAllNodesWithTag(TranscriptRowTags.BUBBLE).assertCountEquals(2)
        compose.onAllNodesWithTag(TranscriptRowTags.SENT_AT).assertCountEquals(1)
    }

    @Test
    fun severalNoticesAreOneCardThatCountsTheOthers() {
        show(
            header = blocked,
            moved = Moved(null),
            delivery = DeliveryProblem("The session did not start.", retries = false, text = "Hallo"),
        )
        compose.onNodeWithTag(SessionBannerTags.DELIVERY).assertExists()
        compose.onAllNodesWithTag(SessionBannerTags.MOVED).assertCountEquals(0)

        compose.onNodeWithText("1 more notice").performClick()
        compose.onNodeWithTag(SessionBannerTags.MOVED).assertExists()
        compose.onNodeWithTag(SessionBannerTags.PUT_BACK).performScrollTo().performClick()
        assertEquals("put-back:Hallo", calls.last())
    }

    @Test
    fun whatTheSessionAsksIsMarkedFirstAndSentByTheButton() {
        show(header = blocked)
        compose.onNodeWithTag(SessionBannerTags.SEND).assertDoesNotExist()
        compose.onNodeWithTag(SessionBannerTags.option("1")).performClick()
        assertFalse(calls.any { it.startsWith("answer") })

        compose.onNodeWithTag(SessionBannerTags.SEND).performScrollTo().performClick()
        assertEquals("answer:1", calls.last())
    }

    @Test
    fun aSessionStuckOnWhatTheAppCannotAskOffersAReport() {
        show(header = blocked.copy(state = SessionState.Attention, blocker = null))
        compose.onNodeWithTag(SessionBannerTags.REPORT).performClick()
        assertEquals("report", calls.last())
    }

    @Test
    fun aFileInAReplyOpensTheViewer() {
        show()
        compose.onNodeWithTag(TranscriptListTags.LIST).performScrollToNode(hasText("budget.csv", substring = true))
        // The reply is one row taller than the screen, so the chip is pressed where it is rather than touched.
        compose.onNodeWithText("budget.csv").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals("file:/home/guest/reisen/suedtirol/budget.csv", calls.last())
    }

    @Test
    fun awayFromTheEndTheWayBackSaysHowMuchArrived() {
        show(ConversationParts.state(rows).copy(following = false, newCount = 3))
        compose.onNodeWithTag(TranscriptTags.NEW_BELOW).performClick()
        assertEquals("end", calls.last())
    }

    @Test
    fun aTableWiderThanThePhoneOpensOnAScreenOfItsOwn() {
        show()
        compose.onNodeWithTag(TranscriptListTags.LIST).performScrollToNode(hasTestTag(MarkdownTableTags.OPEN))
        compose.onNodeWithTag(MarkdownTableTags.OPEN).performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(calls.last(), calls.last().endsWith(":prose:0"))
    }

    @Test
    fun aLongPressCopiesAMessageAndOnALinkCopiesNothingOfIt() {
        val link = Message(1, "s1", MessageType.User, content = "https://example.org/a-long-address")
        val words = Message(2, "s1", MessageType.User, content = "Nur Worte")
        show(ConversationParts.state(ConversationParts.rows(listOf(link, words))))
        val bubbles = compose.onAllNodesWithTag(TranscriptRowTags.BUBBLE)

        bubbles[1].performTouchInput { longClick() }
        compose.onNodeWithTag(PressTags.COPY).performClick()
        assertEquals("copy:m2", calls.last())

        bubbles.onFirst().performTouchInput { longClick() }
        compose.onNodeWithTag(PressTags.COPY_LINK).assertExists()
        compose.onAllNodesWithTag(PressTags.COPY).assertCountEquals(0)
        assertTrue("lifting the finger opened the link", calls.none { it.startsWith("link:") })
    }

    @Test
    fun theLineOfWorkKeepsItsHeightWhileTheRunGrows() {
        val step = ActivityStep("m1:thinking", StepKind.Thought)
        var row by mutableStateOf(
            TranscriptRow.Activity("m1:thinking", null, listOf(step), ActivitySummary.Thought, trailing = true),
        )
        var running by mutableStateOf(true)
        compose.setContent { PaiTheme { Column { ActivityLine(row, running) {} } } }
        val heights =
            mutableListOf(
                compose
                    .onNodeWithTag(ActivityTags.LINE)
                    .fetchSemanticsNode()
                    .size.height,
            )

        fun next(change: () -> Unit) {
            change()
            compose.waitForIdle()
            heights +=
                compose
                    .onNodeWithTag(ActivityTags.LINE)
                    .fetchSemanticsNode()
                    .size.height
        }
        next {
            row =
                row.copy(steps = List(14) { step.copy(key = "s$it") }, summary = ActivitySummary.ThoughtAndLookedUp)
        }
        next { running = false }
        next { row = row.copy(tookSeconds = 754.0, trailing = false) }
        assertEquals(setOf(heights.first()), heights.toSet())
    }

    /** The conversation could not be read, but what the person sent there is hers: it stays in sight, to send or take back. */
    @Test
    fun aMessageNotSentStaysInSightWithoutTheConversation() {
        val own =
            TranscriptRow.Pending(
                "o1",
                Bounded.of("Was koche ich heute?", 10),
                held = false,
                ownId = "1",
                state = PendingState.Failed,
                canPullBack = true,
            )
        show(TranscriptState(phase = TranscriptPhase.Failed("Could not reach the server."), rows = listOf(own)))
        compose.onNodeWithText("Was koche ich heute?").assertIsDisplayed()
        compose.onNodeWithTag(TranscriptRowTags.RETRY).performClick()
        assertTrue("retry:1" in calls)
    }
}
