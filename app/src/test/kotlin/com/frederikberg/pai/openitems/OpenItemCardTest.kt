package com.frederikberg.pai.openitems

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.kit.openitems.OpenItemDraftState
import com.frederikberg.pai.ui.theme.PaiTheme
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
    ) = OpenItem(
        id = "i1",
        kind =
            com.frederikberg.pai.contract
                .OpenItemKind("decision"),
        label = "D1",
        number = 1,
        title = "Plant the tomatoes this week?",
        context = "Frost is over; the bed is ready.",
        recommendation = "yes",
        options = listOf("yes", "no"),
        blocks = true,
        pick = pick,
        state = state,
    )

    private fun show(
        item: OpenItem,
        answerable: Boolean = true,
        movable: Boolean = false,
        showId: Boolean = false,
    ) {
        compose.setContent {
            PaiTheme {
                QuestionCard(
                    item = item,
                    draftState = OpenItemDraftState.None,
                    busy = false,
                    answerable = answerable,
                    showId = showId,
                    actions =
                        CardActions(
                            onChoose = { calls += "choose:$it" },
                            onSend = { calls += "send:$it" },
                            onOwnWords = { calls += "words:$it" },
                            onClose = { calls += "close:$it" },
                            onUndo = { calls += "undo" },
                            onMove = if (movable) ({ calls += "move" }) else null,
                        ),
                )
            }
        }
    }

    @Test
    fun aTapOnlyMarksAnAnswerAndTheButtonUnderTheListSendsIt() {
        show(item())
        compose.onNodeWithTag(OpenItemTags.send(item())).assertDoesNotExist()
        compose.onNodeWithText("Recommended").assertExists()
        compose.onNodeWithText("D1").assertDoesNotExist()
        compose.onNodeWithTag(OpenItemTags.option(item(), "no")).performClick()
        assertEquals(listOf("choose:no"), calls)
    }

    @Test
    fun aMarkedAnswerIsSentAndSelected() {
        val picked = item(pick = "no")
        show(picked)
        compose.onNodeWithTag(OpenItemTags.option(picked, "no")).assertIsSelected()
        compose.onNodeWithTag(OpenItemTags.option(picked, "yes")).assertIsNotSelected()
        compose.onNodeWithTag(OpenItemTags.send(picked)).performClick()
        assertEquals(listOf("send:null"), calls)
    }

    @Test
    fun theOnlyAnswerThereIsGoesWithOneTap() {
        val one = item().copy(options = listOf("Do it"))
        show(one)
        compose.onNodeWithTag(OpenItemTags.option(one, "Do it")).performClick()
        assertEquals(listOf("send:Do it"), calls)
    }

    @Test
    fun whereNoSessionTakesAMessageThereIsNoSendButtonAndTheCardSaysWhereTheMarkGoes() {
        show(item(pick = "no"), answerable = false)
        compose.onNodeWithTag(OpenItemTags.send(item())).assertDoesNotExist()
        compose.onNodeWithText("Picked: no · goes with your next message").assertExists()
    }

    @Test
    fun anOwnAnswerIsWrittenInASheetAndSent() {
        show(item())
        compose.onNodeWithTag(OpenItemTags.ownWords(item())).performClick()
        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_SAVE).assertIsNotEnabled()
        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_FIELD).performTextInput("Only the cherry ones")
        compose.onNodeWithTag(OpenItemTags.OWN_WORDS_SAVE).performClick()
        assertEquals(listOf("send:Only the cherry ones"), calls)
    }

    @Test
    fun notNowFoldsTheCardToALineWhichOpensItAgain() {
        show(item())
        compose.onNodeWithTag(OpenItemTags.notNow(item())).performClick()
        compose.onNodeWithText("Question · not answered").performClick()
        compose.onNodeWithTag(OpenItemTags.card(item())).assertExists()
    }

    @Test
    fun theThreeDotsMakeATodoMoveOrDismiss() {
        show(item(), movable = true)
        for (tag in listOf(OpenItemTags.todo(item()), OpenItemTags.transfer(item()), OpenItemTags.dismiss(item()))) {
            compose.onNodeWithTag(OpenItemTags.more(item())).performClick()
            compose.onNodeWithTag(tag).performClick()
        }
        assertEquals(listOf("close:Todo", "move", "close:Dismissed"), calls)
    }

    @Test
    fun aDismissedItemShowsItsUndoWhereItStood() {
        show(item(state = OpenItemState.Dismissed))
        compose.onNodeWithTag(OpenItemTags.undo(item())).performClick()
        assertEquals(listOf("undo"), calls)
    }
}
