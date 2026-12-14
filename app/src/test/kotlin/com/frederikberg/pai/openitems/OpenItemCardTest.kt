package com.frederikberg.pai.openitems

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemReport
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.kit.openitems.OpenItemDraftState
import com.frederikberg.pai.kit.openitems.OpenItemsStore
import com.frederikberg.pai.kit.openitems.ownWords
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
class OpenItemCardTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun item(
        pick: String? = null,
        state: OpenItemState = OpenItemState.Open,
        options: List<String> = listOf("yes", "no"),
        kind: String = "decision",
    ) = OpenItem(
        id = "i1",
        kind =
            com.frederikberg.pai.contract
                .OpenItemKind(kind),
        label = if (kind == "decision") "D1" else "S1",
        number = 1,
        title = "Plant the tomatoes this week?",
        context = "Frost is over; the bed is ready.",
        recommendation = if (kind == "decision") "yes" else "",
        options = options,
        blocks = true,
        pick = pick,
        state = state,
    )

    private fun show(
        item: OpenItem,
        draftState: OpenItemDraftState = OpenItemDraftState.None,
        inline: Boolean = false,
        busy: Boolean = false,
        transferable: Boolean = false,
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                OpenItemCard(
                    item = item,
                    draftState = draftState,
                    busy = busy,
                    contextAlwaysShown = inline,
                    onChoose = { calls += "choose:$it" },
                    onOwnWords = { calls += "words:$it" },
                    onClose = { calls += "close:$it" },
                    onUndo = { calls += "undo" },
                    onTransfer = if (transferable) ({ calls += "transfer" }) else null,
                )
            }
        }
    }

    @Test
    fun anOpenDecisionOffersItsOptionsOtherTodoAndDismissWithTheRecommendationSaid() {
        show(item())

        compose.onNodeWithText("DECISION · D1").assertExists()
        compose.onNodeWithText("blocks").assertExists()
        compose.onNodeWithText("yes (recommended)").assertExists()
        compose.onNodeWithText("no").assertExists()
        compose.onNodeWithText("Other…").assertExists()
        compose.onNodeWithText("Todo").assertExists()
        compose.onNodeWithText("Dismiss").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/open-item-card.png")
    }

    @Test
    fun tappingAnOptionChoosesItAndTheContextOpensWithTheTitleInAList() {
        show(item())
        compose.onNodeWithText("Frost is over; the bed is ready.").assertDoesNotExist()

        compose.onNodeWithTag(OpenItemTags.option(item(), "no")).performClick()
        compose.onNodeWithText("Plant the tomatoes this week?").performClick()

        assertEquals(listOf("choose:no"), calls)
        compose.onNodeWithText("Frost is over; the bed is ready.").assertExists()
    }

    @Test
    fun insideAReplyTheContextIsAlwaysThere() {
        show(item(), inline = true)
        compose.onNodeWithText("Frost is over; the bed is ready.").assertExists()
    }

    @Test
    fun thePickedOptionIsSelectedAndTheStatusLineSaysItIsNotInTheMessageYet() {
        val picked = item(pick = "no")
        show(picked)

        compose.onNodeWithTag(OpenItemTags.option(picked, "no")).assertIsSelected()
        compose.onNodeWithTag(OpenItemTags.option(picked, "yes")).assertIsNotSelected()
        compose.onNodeWithText("Picked: no · not in your message yet").assertExists()
    }

    @Test
    fun whenTheMessageHoldsThePickTheStatusSaysSoAndAChangedPickSaysWhatTheMessageHas() {
        show(item(pick = "yes"), OpenItemDraftState.InMessage)
        compose.onNodeWithText("In your message").assertExists()
    }

    @Test
    fun aChangedPickSaysWhatTheMessageStillHolds() {
        show(item(pick = "no"), OpenItemDraftState.Changed("yes"))
        compose.onNodeWithText("Changed since added: your message says “yes”").assertExists()
    }

    @Test
    fun todoAndDismissCloseTheItem() {
        val open = item()
        show(open)

        compose.onNodeWithTag(OpenItemTags.todo(open)).performClick()
        compose.onNodeWithTag(OpenItemTags.dismiss(open)).performClick()

        assertEquals(listOf("close:${OpenItemsStore.Closing.Todo}", "close:${OpenItemsStore.Closing.Dismissed}"), calls)
    }

    @Test
    fun transferIsOfferedForAFreeItemOnACardThatHandlesItAndNotForAReportsItem() {
        val free = item()
        show(free, transferable = true)
        compose.onNodeWithTag(OpenItemTags.transfer(free)).performClick()
        assertEquals(listOf("transfer"), calls)
    }

    @Test
    fun aReportsItemHasNoTransfer() {
        val inReport = item().copy(report = OpenItemReport("r1", "Weekly"))
        show(inReport, transferable = true)
        compose.onNodeWithTag(OpenItemTags.transfer(inReport)).assertDoesNotExist()
    }

    @Test
    fun nothingCanBePressedWhileAWriteIsInFlight() {
        val open = item()
        show(open, busy = true)
        compose.onNodeWithTag(OpenItemTags.option(open, "yes")).performClick()
        assertEquals(emptyList<String>(), calls)
    }

    private fun showForm(
        item: OpenItem,
        initial: String = item.ownWords.orEmpty(),
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                var text by remember { mutableStateOf(initial) }
                OwnWordsForm(
                    item,
                    text,
                    { text = it },
                    onSave = { calls += "words:$it" },
                    onRemove = { calls += "words:null" },
                    onCancel = { calls += "cancel" },
                )
            }
        }
    }

    @Test
    fun ownWordsAreSavedOnlyOnceSomethingIsWritten() {
        showForm(item())

        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_FIELD).performTextInput("Only the cherry ones")
        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_SAVE).performClick()

        assertEquals(listOf("words:Only the cherry ones"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/own-words-form.png")
    }

    @Test
    fun anOwnWordsPickMarksOtherAsSelected() {
        val picked = item(pick = "Only the cherry ones")
        show(picked)
        compose.onNodeWithTag(OpenItemTags.ownWords(picked)).assertIsSelected()
    }

    @Test
    fun editedOwnWordsReplaceTheOldOnes() {
        showForm(item(pick = "Only the cherry ones"))

        compose.onNodeWithText("Only the cherry ones").assertExists()
        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_FIELD).performTextReplacement("All of them")
        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_SAVE).performClick()

        assertEquals(listOf("words:All of them"), calls)
    }

    @Test
    fun removeTakesAnOwnWordsPickAwayAndCancelLeavesIt() {
        showForm(item(pick = "Only the cherry ones"))

        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_REMOVE).performClick()
        compose.onNodeWithText("Cancel").performClick()

        assertEquals(listOf("words:null", "cancel"), calls)
    }

    @Test
    fun aDismissedItemShowsItsUndoWhereItStood() {
        val dismissed = item(state = OpenItemState.Dismissed)
        show(dismissed)

        compose.onNodeWithText("Dismissed").assertExists()
        compose.onNodeWithTag(OpenItemTags.undo(dismissed)).performClick()
        assertEquals(listOf("undo"), calls)
    }

    @Test
    fun anAnsweredItemSaysHowItEndedAndOffersNothing() {
        show(item(state = OpenItemState.Answered).copy(answer = "yes"))
        compose.onNodeWithText("Answered: yes").assertExists()
        compose.onNodeWithText("Todo").assertDoesNotExist()
    }

    @Test
    fun aSuggestionOffersDoItAndDoesNotCallItRecommended() {
        show(item(options = listOf("Do it"), kind = "act"))
        compose.onNodeWithText("SUGGESTION · S1").assertExists()
        compose.onNodeWithText("Do it").assertExists()
    }
}
