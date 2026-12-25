package com.frederikberg.pai.transcript

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.contract.Blocker
import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.BlockerOption
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.kit.fixtures.TranscriptFixtures
import com.frederikberg.pai.kit.net.RawBody
import com.frederikberg.pai.kit.transcript.Landing
import com.frederikberg.pai.kit.transcript.LandingTarget
import com.frederikberg.pai.kit.transcript.MessageRouting
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.TimeLabels
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptState
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class TranscriptScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val rows =
        ContractJson
            .decodeFromString(
                ListSerializer(Message.serializer()),
                TranscriptFixtures.patterns.getValue("GET /api/session/{id}/messages"),
            ).flatMap { MessageRouting.rows(it, TimeLabels(ZoneOffset.UTC)) }

    private val header =
        SessionHeader(
            displayState = DisplayState.Blocked,
            state = SessionState.Blocked,
            blocker =
                Blocker(
                    BlockerKind.PermissionPrompt,
                    "Allow editing plan.md?",
                    listOf(BlockerOption("1", "Yes"), BlockerOption("2", "No")),
                ),
            modelLabel = "Opus 5.5",
            noMemory = true,
            tokens = 18_400,
            agents = 1,
            tasks = 0,
            workingDir = "/home/guest/garden",
            lastError = "The session did not take the message.",
        )

    private fun show(
        state: TranscriptState,
        landingAt: Int = 0,
        header: SessionHeader = this.header,
    ) {
        val source = AttachmentSource { RawBody(ByteArray(0), "image/png", null) }
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TranscriptScreen(
                    title = "Plan the garden",
                    state = state,
                    header = header,
                    movedText = "This conversation moved to another machine.",
                    listState = LazyListState(landingAt),
                    list = ListCallbacks({}, {}, {}, {}, { _, _ -> }, { calls += "landed" }, { calls += "older" }, {}),
                    rows =
                        RowContext(
                            sessionId = "s1",
                            expanded = state.expanded,
                            marked = state.marked,
                            source = source,
                            onToggle = { calls += "toggle:$it" },
                            onShowMore = { calls += "more:$it" },
                            onOpenFile = { path, _ -> calls += "file:$path" },
                            onLink = { calls += "link:$it" },
                            onFork = { calls += "fork:$it" },
                            onPullBack = {},
                            item = { _, _ -> },
                            listen = {},
                        ),
                    actions =
                        TranscriptActions(
                            onBack = {},
                            onRetry = {},
                            onJumpToEnd = { calls += "end" },
                            onAnswer = { calls += "answer:$it" },
                            onRestart = {},
                            onOpenMoved = { calls += "moved" },
                            onOpenSearch = {},
                            onCloseSearch = {},
                            onSearchText = {},
                            onSearchKind = {},
                            onSearchOlder = {},
                            onSearchNewer = {},
                            onFeedback = {},
                            onExport = {},
                            onOpenTerminal = { calls += "terminal" },
                        ),
                    slots = TranscriptSlots(),
                )
            }
        }
    }

    private fun ready() =
        TranscriptState(
            phase = TranscriptPhase.Ready,
            rows = rows,
            landing = Landing(LandingTarget.End, null, 1),
            expanded = setOf("m105:call:c2", "m107:diff:0"),
        )

    @Test
    fun theHeaderAndEveryBannerShowWhatTheSessionSays() {
        show(ready())

        compose.onNodeWithTag(SessionBannerTags.NO_MEMORY).assertExists()
        compose.onNodeWithText("Opus 5.5").assertExists()
        compose.onNodeWithText("Allow editing plan.md?").assertExists()
        compose.onNodeWithTag(SessionBannerTags.DELIVERY).assertExists()
        compose.onNodeWithTag(SessionBannerTags.MOVED).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/transcript_banners.png")

        compose.onNodeWithTag(SessionBannerTags.option("1")).performClick()
        assertEquals("answer:1", calls.last())
    }

    @Test
    fun aFailedSendAndATerminalOnlyBannerEachLeadToTheTerminal() {
        show(ready())
        compose.onNodeWithTag(SessionBannerTags.DELIVERY_TERMINAL).performClick()
        assertEquals("terminal", calls.last())
        // A question with answer buttons is answered there; only the ones the app cannot answer point on.
        compose.onAllNodes(hasTestTag(SessionBannerTags.BLOCKER_TERMINAL)).assertCountEquals(0)
    }

    @Test
    fun aBannerThatSaysOnlyTheTerminalCanHelpHasAWayThere() {
        show(ready(), header = header.copy(state = SessionState.Attention, blocker = null, lastError = null))

        compose.onNodeWithTag(SessionBannerTags.BLOCKER_TERMINAL).performClick()
        assertEquals("terminal", calls.last())
    }

    @Test
    fun theFixtureSessionDrawsEveryRowKind() {
        show(ready(), header = header.copy(state = SessionState.Ready, blocker = null, lastError = null))
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/transcript_end.png")

        val list = compose.onNodeWithTag(TranscriptListTags.LIST)
        list.performScrollToNode(hasTestTag(TranscriptRowTags.DIVIDER))
        list.performScrollToNode(hasTestTag(TranscriptRowTags.BUBBLE))
        list.performScrollToNode(hasTestTag(TranscriptRowTags.PROSE))
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/transcript_reply.png")
        list.performScrollToNode(hasTestTag(TranscriptRowTags.CARD))
    }

    @Test
    fun aFileInAReplyOpensTheViewer() {
        show(ready(), header = header.copy(state = SessionState.Ready, blocker = null, lastError = null))

        compose.onNodeWithTag(TranscriptListTags.LIST).performScrollToNode(hasText("budget.csv"))
        // The reply is one row taller than the screen, so the chip is pressed where it is rather than touched.
        compose.onNodeWithText("budget.csv").performSemanticsAction(SemanticsActions.OnClick)

        assertEquals("file:/home/guest/reisen/suedtirol/budget.csv", calls.last())
    }

    @Test
    fun awayFromTheEndTheWayBackSaysHowMuchArrived() {
        show(ready().copy(following = false, newCount = 3))

        compose.onNodeWithText("3 new").performClick()
        assertEquals("end", calls.last())
    }
}
