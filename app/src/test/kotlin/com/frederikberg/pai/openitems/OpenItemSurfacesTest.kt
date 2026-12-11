package com.frederikberg.pai.openitems

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.frederikberg.pai.kit.openitems.OpenItemPinFilter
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
            PaiTheme(dynamicColor = false) {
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

        compose.onNodeWithText("D1 Decision 1 — answered: yes").assertExists()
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
        compose.onNodeWithText("D1 Decision 1 — answered: yes").performClick()
        assertEquals(listOf("d1"), toggled)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/inline-item-reopened.png")
    }

    @Test
    fun aMovedItemSaysWhereItWent() {
        val moved = decision(1, OpenItemState.Moved).copy(movedTo = DecisionMovedTo("x", "Another session", 3))
        show(InlineItemDisplay.Closed(moved))
        compose.onNodeWithText("D1 Decision 1 — moved to Another session as D3").assertExists()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class ItemsPinTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(
        items: List<OpenItem>,
        open: Boolean,
        add: AddToMessage = AddToMessage.Disabled,
        filter: OpenItemPinFilter = OpenItemPinFilter.All,
        expanded: String? = null,
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                ItemsPinView(
                    items = items,
                    addToMessage = add,
                    isOpen = open,
                    onToggle = { calls += "toggle" },
                    onAdd = { calls += "add" },
                    filter = filter,
                    onFilter = { calls += "filter:$it" },
                    expandedId = expanded,
                    onExpand = { calls += "expand:$it" },
                    onAllRecommended = { calls += "all-recommended" },
                    onOpenReport = { calls += "report:${it.id}" },
                    card = { Text("card of ${it.label}") },
                )
            }
        }
    }

    private val mixed =
        listOf(
            decision(1, pick = "yes"),
            decision(2, report = OpenItemReport("r1", "Garden report")),
            suggestion(1),
        )

    @Test
    fun foldedItIsOneRowOfCountsWithAddToMessage() {
        show(mixed, open = false, add = AddToMessage.Add(1))

        compose.onNodeWithText("3 open · 2 decisions · 1 suggestion · 1 picked").assertExists()
        compose.onNodeWithText("Show").assertExists()
        compose.onNodeWithText("Add 1 to message").assertExists()
        compose.onNodeWithTag(PinTags.row(decision(1))).assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/items-pin-folded.png")

        compose.onNodeWithTag(PinTags.TOGGLE).performClick()
        compose.onNodeWithTag(AddToMessageTags.BUTTON).performClick()
        assertEquals(listOf("toggle", "add"), calls)
    }

    @Test
    fun nothingOpenMeansNothingDrawn() {
        show(listOf(decision(1, OpenItemState.Answered)), open = true)
        compose.onNodeWithTag(PinTags.PIN).assertDoesNotExist()
    }

    @Test
    fun openItListsFreeItemsThenEachReportWithItsItemsAndAnItemUnfoldsItsCard() {
        show(mixed, open = true, expanded = "d1")

        compose.onNodeWithText("Hide").assertExists()
        compose.onNodeWithTag(PinTags.row(decision(1))).assertExists()
        compose.onNodeWithTag(PinTags.REPORT).assertExists()
        compose.onNodeWithText("card of D1").assertExists()
        compose.onNodeWithText("card of S1").assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/items-pin-open.png")

        compose.onNodeWithTag(PinTags.row(suggestion(1))).performClick()
        compose.onNodeWithTag(PinTags.REPORT).performClick()
        compose.onNodeWithTag(PinTags.ALL_RECOMMENDED).performClick()
        assertEquals(listOf("expand:s1", "report:r1", "all-recommended"), calls)
    }

    @Test
    fun theFilterRowAppearsAboveTenItems() {
        show((1..11).map { decision(it) }, open = true)
        compose.onNodeWithText("Suggestions").assertExists()
        compose.onNodeWithText("Picked").performClick()
        assertEquals(listOf("filter:Picked"), calls)
    }

    @Test
    fun noFilterRowForAShortList() {
        show(mixed, open = true)
        compose.onNodeWithText("Suggestions").assertDoesNotExist()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class OpenItemsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(state: OpenItemsState) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                OpenItemsScreen(
                    state = state,
                    refreshing = false,
                    onRefresh = { calls += "refresh" },
                    onDismissAll = { calls += "dismiss-all:${it.items.size}" },
                    onOpenReport = { calls += "report:$it" },
                    onOpenSession = { calls += "session:$it" },
                    onNewSession = { calls += "new-session" },
                    onBack = { calls += "back" },
                    card = { Text("card of ${it.label}") },
                )
            }
        }
    }

    private val report = OpenItemReport("r1", "Garden report", "2026-11-22T08:00:00+00:00")

    @Test
    fun beforeTheFirstReadItSaysLoadingAndAfterAnEmptyOneNothingWaits() {
        show(OpenItemsState())
        compose.onNodeWithText("Loading…").assertExists()
    }

    @Test
    fun anEmptyListSaysNothingIsWaiting() {
        show(OpenItemsState(loaded = true))
        compose.onNodeWithTag(OpenItemsTags.EMPTY).assertExists()
    }

    @Test
    fun decisionsAreNeedsYouAndSuggestionsAreYouCouldEachGroupedByItsOwner() {
        show(
            OpenItemsState(
                items = listOf(decision(1, report = report), decision(2), suggestion(1), suggestion(2)),
                loaded = true,
            ),
        )

        compose.onNodeWithText("NEEDS YOU · 2").assertExists()
        compose.onNodeWithText("YOU COULD · 2").assertExists()
        compose.onNodeWithText("Report: Garden report").assertExists()
        compose.onAllNodesWithText("Session: Plan the garden").assertCountEquals(2)
        compose.onNodeWithText("card of D1").assertExists()
        compose.onNodeWithText("card of S2").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/open-items.png")
    }

    @Test
    fun aGroupLinksToItsReportAndSession() {
        show(OpenItemsState(items = listOf(decision(1, report = report)), loaded = true))

        compose.onNodeWithText("Open report").performClick()
        compose.onNodeWithText("Open session").performClick()

        assertEquals(listOf("report:r1", "session:$SESSION"), calls)
    }

    @Test
    fun dismissAllAsksFirstAndOnlyGroupsWithSuggestionsOfferIt() {
        val items = listOf(decision(1), suggestion(1), suggestion(2))
        show(OpenItemsState(items = items, loaded = true))
        val group =
            com.frederikberg.pai.kit.openitems.OpenItemSections
                .of(items)
                .youCould
                .single()

        compose.onNodeWithTag(OpenItemsTags.dismissAll(group)).performClick()
        compose.onNodeWithText("Dismiss all?").assertExists()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithTag(OpenItemsTags.DISMISS_ALL_CONFIRM).performClick()

        assertEquals(listOf("dismiss-all:3"), calls)
    }

    @Test
    fun aGroupOfOnlyDecisionsOffersNoDismissAll() {
        val items = listOf(decision(1))
        show(OpenItemsState(items = items, loaded = true))
        val group =
            com.frederikberg.pai.kit.openitems.OpenItemSections
                .of(items)
                .needsYou
                .single()
        compose.onNodeWithTag(OpenItemsTags.dismissAll(group)).assertDoesNotExist()
    }

    @Test
    fun pickedItemsAreCountedAndAWriteErrorIsShown() {
        show(
            OpenItemsState(
                items = listOf(decision(1, pick = "yes")),
                loaded = true,
                error = "This item was answered, closed or changed meanwhile.",
            ),
        )
        compose.onNodeWithText("1 picked · sent from the report or the session").assertExists()
        compose.onNodeWithText("This item was answered, closed or changed meanwhile.").assertExists()
    }

    @Test
    fun aFailedReadIsShownAndTheItemsStayAndABackPressLeaves() {
        show(OpenItemsState(items = listOf(decision(1)), loaded = true, loadError = "no connection"))
        compose.onNodeWithText("no connection").assertExists()
        compose.onNodeWithText("card of D1").assertExists()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("back"), calls)
    }
}
