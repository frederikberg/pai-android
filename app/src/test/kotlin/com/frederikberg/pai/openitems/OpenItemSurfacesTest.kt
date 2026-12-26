package com.frederikberg.pai.openitems

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.contract.DecisionMovedTo
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemReport
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.openitems.InlineItemDisplay
import com.frederikberg.pai.kit.openitems.OpenItemDraftState
import com.frederikberg.pai.kit.openitems.OpenItemsState
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SESSION = "00000000-0000-4000-8000-0000000000a1"

private fun owner() =
    OpenItemOwner(
        OpenItemOwnerKind.Session,
        SESSION,
        "Plan the garden",
        "ready",
        null,
        "2026-11-20T09:30:00+00:00",
    )

private fun decision(
    number: Int,
    state: OpenItemState = OpenItemState.Open,
    pick: String? = null,
    report: OpenItemReport? = null,
    title: String = "Decision $number",
    answer: String? = null,
) = OpenItem(
    id = "d$number",
    kind = OpenItemKind.Decision,
    label = "D$number",
    number = number,
    title = title,
    context = "Context of $number",
    recommendation = "yes",
    options = listOf("yes", "no"),
    state = state,
    pick = pick,
    answer = answer,
    owner = owner(),
    report = report,
    createdAt = "2026-11-20T09:00:00+00:00",
)

private fun suggestion(number: Int) =
    OpenItem(
        id = "s$number",
        kind = OpenItemKind.Act,
        label = "S$number",
        number = number,
        title = "Suggestion $number",
        options = listOf("Do it"),
        owner = owner(),
        createdAt = "2026-11-20T09:00:00+00:00",
    )

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class InlineItemTest {
    @get:Rule
    val compose = createComposeRule()

    private val toggled = mutableListOf<String>()

    private fun show(display: InlineItemDisplay) {
        compose.setContent {
            PaiTheme {
                InlineItem(display, onToggleReopened = { toggled += it }, openCard = { Text("card of ${it.label}") })
            }
        }
    }

    @Test
    fun anOpenItemDrawsTheCardNotALine() {
        show(InlineItemDisplay.Open(decision(1), OpenItemDraftState.None))
        compose.onNodeWithText("card of D1").assertExists()
    }

    @Test
    fun aMarkerNobodyKnowsStaysAsText() {
        show(InlineItemDisplay.Marker("{{D9}}"))
        compose.onNodeWithText("{{D9}}").assertExists()
    }

    @Test
    fun aLoadingPlaceDrawsNothing() {
        show(InlineItemDisplay.Loading)
        compose.onNodeWithText("{{D1}}").assertDoesNotExist()
        compose.onNodeWithText("card of D1").assertDoesNotExist()
    }

    @Test
    fun aDecisionBlockWithoutACardDrawsItsTitleAndBodyWithoutAnswers() {
        show(InlineItemDisplay.BlockText("Plant?", "Frost is over."))
        compose.onNodeWithTag(InlineItemTags.BLOCK).assertExists()
        compose.onNodeWithText("Plant?").assertExists()
        compose.onNodeWithText("Frost is over.").assertExists()
    }

    @Test
    fun aClosedItemIsOneLineThatOpensWhenTapped() {
        val closed = decision(1, OpenItemState.Answered, answer = "yes")
        show(InlineItemDisplay.Closed(closed))

        compose.onNodeWithText("You answered: yes").assertExists()
        compose.onNodeWithText("Context of 1").assertDoesNotExist()
        compose.onNodeWithTag(InlineItemTags.line(closed)).performClick()
        assertEquals(listOf("d1"), toggled)
    }

    @Test
    fun aReopenedItemShowsRecommendationContextAndOptionsAndClosesAgainFromItsLine() {
        val closed = decision(1, OpenItemState.Answered, answer = "yes")
        show(InlineItemDisplay.Reopened(closed))

        compose.onNodeWithText("Recommended: yes").assertExists()
        compose.onNodeWithText("Context of 1").assertExists()
        compose.onNodeWithText("no").assertExists()
        compose.onNodeWithText("You answered: yes").performClick()
        assertEquals(listOf("d1"), toggled)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/inline-item-reopened.png")
    }

    @Test
    fun aMovedItemSaysWhereItWent() {
        val moved = decision(1, OpenItemState.Moved).copy(movedTo = DecisionMovedTo("x", "Another session", 3))
        show(InlineItemDisplay.Closed(moved))
        compose.onNodeWithText("Moved to Another session").assertExists()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class ItemsStripTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(
        items: List<OpenItem>,
        ready: Int = 0,
    ) {
        compose.setContent {
            PaiTheme {
                StripLine(
                    items = items,
                    ready = ready,
                    add = AddToMessage.Disabled,
                    onOpen = { calls += "open" },
                    onSend = { calls += "send" },
                    onAdd = { calls += "add" },
                )
            }
        }
    }

    @Test
    fun itSaysHowManyQuestionsWaitAndATapGoesToThem() {
        show(listOf(decision(1), decision(2), suggestion(1)))
        compose.onNodeWithText("2 questions are waiting for you").assertExists()
        compose.onNodeWithTag(PinTags.SEND).assertDoesNotExist()
        compose.onNodeWithTag(PinTags.PIN).performClick()
        assertEquals(listOf("open"), calls)
    }

    @Test
    fun markedAnswersAreSentFromTheLine() {
        show(listOf(decision(1, pick = "yes")), ready = 1)
        compose.onNodeWithText("1 answer ready").assertExists()
        compose.onNodeWithTag(PinTags.SEND).performClick()
        assertEquals(listOf("send"), calls)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class OpenItemsListTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(state: OpenItemsState) {
        compose.setContent {
            PaiTheme {
                OpenItemsList(
                    state = state,
                    refreshing = false,
                    onRefresh = { calls += "refresh" },
                    links =
                        OpenItemLinks(
                            onOpenReport = { calls += "report:$it" },
                            onOpenSession = { calls += "session:$it" },
                            onNewSession = { calls += "new-session" },
                        ),
                    card = { Text("card of ${it.label}") },
                )
            }
        }
    }

    private val report = OpenItemReport("r1", "Garden report", "2026-11-22T08:00:00+00:00")

    @Test
    fun beforeTheFirstReadItSaysLoading() {
        show(OpenItemsState())
        compose.onNodeWithText("Loading…").assertExists()
    }

    @Test
    fun anEmptyListSaysNothingIsWaiting() {
        show(OpenItemsState(loaded = true))
        compose.onNodeWithTag(OpenItemsTags.EMPTY).assertExists()
    }

    @Test
    fun aGroupLabelLeadsToItsReportOrSession() {
        show(OpenItemsState(items = listOf(decision(1, report = report), decision(2)), loaded = true))

        compose.onNodeWithText("Garden report").performClick()
        compose.onNodeWithText("Plan the garden").performClick()

        assertEquals(listOf("report:r1", "session:$SESSION"), calls)
        compose.onNodeWithText("card of D1").assertExists()
    }

    @Test
    fun anItemClosedHereKeepsItsPlaceInItsGroup() {
        show(
            OpenItemsState(
                items = listOf(decision(1, OpenItemState.Dismissed), decision(2)),
                loaded = true,
                error = "This item was answered, closed or changed meanwhile.",
            ),
        )
        compose.onNodeWithText("card of D1").assertExists()
        compose.onNodeWithText("This item was answered, closed or changed meanwhile.").assertExists()
    }
}
