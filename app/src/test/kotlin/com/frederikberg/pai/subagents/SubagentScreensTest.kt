package com.frederikberg.pai.subagents

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SubagentAgentState
import com.frederikberg.pai.contract.SubagentControls
import com.frederikberg.pai.contract.SubagentControlsResponse
import com.frederikberg.pai.contract.SubagentMessageLands
import com.frederikberg.pai.contract.SubagentNudge
import com.frederikberg.pai.contract.SubagentNudgeKind
import com.frederikberg.pai.contract.SubagentNudgeState
import com.frederikberg.pai.kit.subagents.SubagentControlsState
import com.frederikberg.pai.kit.subagents.SubagentListState
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun agent(
    id: String,
    name: String? = null,
    description: String? = null,
    type: String? = "general-purpose",
    model: String? = null,
    tokens: Long = 0,
) = Session(
    id = id,
    sessionType = "home",
    status = SessionStatus.Active,
    kind = SessionKind.Subagent,
    parentSessionId = "parent",
    subagentName = name,
    subagentDescription = description,
    subagentType = type,
    subagentModel = model,
    sessionTokens = tokens,
    lastActivityAt = "2026-11-20T09:30:00+00:00",
)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class SubagentListScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()

    private fun show(
        state: SubagentListState,
        parentTitle: String? = "Plan the garden",
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                SubagentListScreen(state, parentTitle, onOpen = { opened += it.id }, onLoadMore = {}, onBack = {
                    opened +=
                        "back"
                })
            }
        }
    }

    @Test
    fun theListNamesItsParentAndShowsEachAgentByNameWithTypeModelAndTokens() {
        show(
            SubagentListState(
                subagents =
                    listOf(
                        agent("a", name = "Scout", description = "Looks around", model = "opus", tokens = 18_400),
                        agent("b", description = "Compares prices", type = "researcher"),
                        agent("c", type = null),
                    ),
                loaded = true,
            ),
        )

        compose.onNodeWithText("of Plan the garden").assertExists()
        compose.onNodeWithText("Scout").assertExists()
        compose.onNodeWithText("Looks around").assertExists()
        compose.onNodeWithText("Compares prices").assertExists()
        compose.onNodeWithText("researcher").assertExists()
        compose.onNodeWithText("an unnamed agent").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/subagent-list.png")
    }

    @Test
    fun aRowOpensTheAgentsTranscript() {
        val a = agent("a", name = "Scout")
        show(SubagentListState(subagents = listOf(a), loaded = true))
        compose.onNodeWithTag(SubagentListTags.row(a)).performClick()
        assertEquals(listOf("a"), opened)
    }

    @Test
    fun anEmptyListSaysSoOnlyOnceLoaded() {
        show(SubagentListState())
        compose.onNodeWithText("Loading…").assertExists()
    }

    @Test
    fun noSubagentsIsStated() {
        show(SubagentListState(loaded = true), parentTitle = null)
        compose.onNodeWithTag(SubagentListTags.EMPTY).assertExists()
        compose.onNodeWithText("of Plan the garden").assertDoesNotExist()
    }

    @Test
    fun aFailedPageIsShownBelowTheRows() {
        show(SubagentListState(subagents = listOf(agent("a", name = "Scout")), loaded = true, error = "offline"))
        compose.onNodeWithText("offline").assertExists()
        compose.onNodeWithText("Scout").assertExists()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class SubagentBarTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(state: SubagentControlsState) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                SubagentBarContent(
                    state = state,
                    label = "Scout",
                    parentId = "parent",
                    onText = { calls += "text:$it" },
                    onSend = { calls += "send" },
                    onStop = { calls += "stop" },
                    onConfirmEnd = { calls += "confirm:$it" },
                    onOpenParent = { calls += "parent:$it" },
                )
            }
        }
    }

    private fun running(
        text: String = "",
        nudges: List<SubagentNudge> = emptyList(),
        controls: SubagentControls =
            SubagentControls(
                canNudge = true,
                canInterrupt = true,
                agentState = SubagentAgentState.Running,
                messageLands = SubagentMessageLands.NextToolRound,
            ),
    ) = SubagentControlsState(response = SubagentControlsResponse(controls, nudges), text = text)

    @Test
    fun aRunningAgentTakesAMessageAndTheHintsSayWhenItArrivesAndWhatStopDoes() {
        show(running())

        compose.onNodeWithText("Message Scout").assertExists()
        compose.onNodeWithText("Send reaches it after its current step, while it keeps working.").assertExists()
        compose
            .onNodeWithText(
                "Stop ends what it is doing now; it keeps everything, and a message later resumes it.",
            ).assertExists()
        compose.onNodeWithTag(SubagentBarTags.SEND).assertIsNotEnabled()
        compose.onNodeWithText("Stop").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/subagent-bar.png")
    }

    @Test
    fun typingEnablesSendAndTurnsStopIntoStopAndSend() {
        show(running(text = "go on with B"))

        compose.onNodeWithTag(SubagentBarTags.SEND).assertIsEnabled()
        compose.onNodeWithText("Stop & send").assertExists()
        compose.onNodeWithTag(SubagentBarTags.SEND).performClick()
        compose.onNodeWithTag(SubagentBarTags.STOP).performClick()
        assertEquals(listOf("send", "stop"), calls)
    }

    @Test
    fun theTypedTextGoesToTheStore() {
        show(running())
        compose.onNodeWithTag(SubagentBarTags.FIELD).performTextInput("hi")
        assertEquals(listOf("text:hi"), calls)
    }

    @Test
    fun aListedMessageShowsHowFarItGotWithTheReasonWhenItFailed() {
        show(
            running(
                nudges =
                    listOf(
                        SubagentNudge(
                            "1",
                            SubagentNudgeKind.Message,
                            "use B",
                            SubagentNudgeState.Relayed,
                            SubagentMessageLands.EndOfTurn,
                        ),
                        SubagentNudge(
                            "2",
                            SubagentNudgeKind.Interrupt,
                            "",
                            SubagentNudgeState.Failed,
                            error = "It was gone",
                        ),
                    ),
            ),
        )
        compose.onNodeWithText("Passed on").assertExists()
        compose.onNodeWithText("use B — reaches it when it finishes what it is doing").assertExists()
        compose.onNodeWithText("Failed").assertExists()
        compose.onNodeWithText("no message — It was gone").assertExists()
    }

    @Test
    fun anAgentThatCannotBeMessagedSaysWhyAndOffersNothingToType() {
        show(
            running(
                controls =
                    SubagentControls(
                        canNudge = false,
                        canInterrupt = false,
                        reason = "It was stopped from outside its conversation.",
                    ),
            ),
        )
        compose.onNodeWithTag(SubagentBarTags.READ_ONLY).assertExists()
        compose.onNodeWithText("It was stopped from outside its conversation.").assertExists()
        compose.onNodeWithTag(SubagentBarTags.FIELD).assertDoesNotExist()
        compose.onNodeWithTag(SubagentBarTags.END).assertDoesNotExist()
    }

    @Test
    fun beforeTheControlsAreReadTheBarIsReadOnlyWithTheReasonItCouldNotLoad() {
        show(SubagentControlsState(loadError = "no connection"))
        compose.onNodeWithText("This is a subagent's transcript — read-only.").assertExists()
        compose.onNodeWithText("no connection").assertExists()
    }

    @Test
    fun endingAForegroundAgentAsksOnceBeforeItEndsForGood() {
        val foreground =
            SubagentControls(
                canNudge = false,
                canInterrupt = true,
                canResumeAfterInterrupt = false,
                reason = "Its conversation waits on it.",
            )
        show(running(controls = foreground))
        compose.onNodeWithText("End agent").performClick()
        assertEquals(listOf("confirm:true"), calls)
    }

    @Test
    fun onceArmedTheEndButtonEndsItAndCancelDisarms() {
        val foreground = SubagentControls(canNudge = false, canInterrupt = true, canResumeAfterInterrupt = false)
        show(running(controls = foreground).copy(isConfirmingEnd = true))

        compose.onNodeWithText("End Scout for good? Its conversation goes on without it.").assertExists()
        compose.onNodeWithTag(SubagentBarTags.END_CANCEL).performClick()
        compose.onNodeWithTag(SubagentBarTags.END).performClick()
        assertEquals(listOf("confirm:false", "stop"), calls)
    }

    @Test
    fun theParentConversationIsOneTapAway() {
        show(running())
        compose.onNodeWithTag(SubagentBarTags.OPEN_PARENT).performClick()
        assertEquals(listOf("parent:parent"), calls)
    }

    @Test
    fun nothingCanBePressedWhileAStopIsInFlight() {
        show(running().copy(isStopping = true))
        compose.onNodeWithText("Stopping…").assertExists()
        compose.onNodeWithTag(SubagentBarTags.STOP).assertIsNotEnabled()
    }
}
