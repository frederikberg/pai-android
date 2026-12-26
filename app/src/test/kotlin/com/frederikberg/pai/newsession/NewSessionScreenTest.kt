package com.frederikberg.pai.newsession

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.composer.GuestSpace
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.drafts.DraftEntry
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
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class NewSessionScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val types = listOf(SessionType("ns-anja", "Anja", "home"), SessionType("ultrafast", "Ultra-fast", "bolt"))
    private val spaces = listOf(GuestSpace("anja", "Anja", shared = false), GuestSpace("familie", "Familie", true))

    private val guestTypes = types + SessionType("ns-familie", "Familie", "home", shared = true)

    private fun pickers(
        type: String,
        of: List<SessionType> = types,
    ) = NewSessionRules.pickers(DraftEntry(sessionType = type), of, null, false)

    private fun show(state: NewSessionState) =
        compose.setContent {
            PaiTheme {
                NewSessionScreen(
                    state = state,
                    onBack = {},
                    onType = { calls += "type:$it" },
                    onModel = {},
                    onThinking = {},
                    onNoMemory = { calls += "no-memory:$it" },
                    onPickFolder = { calls += "folder" },
                    usageBadge = {},
                    composer = { Text("composer") },
                    onSpace = { calls += "space:$it" },
                    onTakeOff = { things -> calls += "off:" + things.joinToString(",") { it.id } },
                    onOpenThing = { calls += "open:${it.id}" },
                )
            }
        }

    @Test
    fun theOwnerChoosesAKindAFolderAndMemory() {
        show(NewSessionState(pickers = pickers("ns-anja"), claudeSignedOut = true))

        compose.onNodeWithTag(NewSessionTags.CLAUDE_BANNER).assertExists()
        compose.onNodeWithTag(NewSessionTags.MODEL).assertDoesNotExist()
        compose.onNodeWithTag(NewSessionTags.STRIP).assertDoesNotExist()
        compose.onNodeWithTag(NewSessionTags.OPTIONS).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.FOLDER).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.NO_MEMORY).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.KIND).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.type("ultrafast")).performClick()
        compose.waitForIdle()

        assertEquals(listOf("folder", "no-memory:true", "type:ultrafast"), calls)
    }

    @Test
    fun aGuestMayPickAFolderAndSaysWhereASharedUltraFastChatIsKept() {
        show(
            NewSessionState(
                pickers = pickers("ultrafast"),
                guest = true,
                spaces = spaces,
                space = spaces[1],
            ),
        )

        compose.onNodeWithTag(NewSessionTags.STRIP).assertIsDisplayed()
        compose.onNodeWithText("Everyone in Familie can read this chat").assertIsDisplayed()
        compose.onNodeWithTag(NewSessionTags.space("anja")).performClick()
        assertEquals(listOf("space:anja"), calls)
        compose.onNodeWithTag(NewSessionTags.OPTIONS).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.FOLDER).assertExists()
    }

    @Test
    fun aStartModelThatCannotStartIsSaidUnderTheChoicesAndTheMistralModelsStayInTheirGroup() {
        val catalog =
            ContractJson.decodeFromString(
                SessionModelsResponse.serializer(),
                """{"models":[
                     {"id":"opus","effort_levels":["low"],"label":"Opus","engine":"claude","billing":"claude_plan"},
                     {"id":"vibe:large","effort_levels":[],"label":"Mistral Large 4","engine":"vibe",
                      "billing":"mistral_plan","payer_label":"Mistral plan"}],
                   "default_model":"opus","fast_default_model":"sonnet","fast_default_thinking":"low",
                   "groups":[{"engine":"claude","label":"Claude","caption":"Claude plan"},
                             {"engine":"vibe","label":"Mistral","caption":"Mistral plan"}],
                   "mistral_offer":{"available":false,"reason":"guest_share_used_up"},
                   "start":{"model":"vibe:large","available":false,"note":"Your start model Mistral Large 4 is used up for now."},
                   "ultrafast":{"default_model":"a/b","default_thinking":"low","models":[]}}""",
            )
        val picked = NewSessionRules.pickers(DraftEntry(sessionType = "home"), types, catalog, false)
        show(NewSessionState(pickers = picked, guest = true))

        compose.onNodeWithTag(NewSessionTags.OPTIONS).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.START_NOTE).performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/new-session-start-note.png")
    }

    @Test
    fun switchingTheSpeedLeavesTheChatWithTheSamePeople() {
        show(
            NewSessionState(
                pickers = pickers("ns-familie", guestTypes),
                guest = true,
                spaces = spaces,
                space = spaces[0],
            ),
        )
        compose.onNodeWithText("Everyone in Familie can read this chat").assertIsDisplayed()
        compose.onNodeWithTag(NewSessionTags.space("anja")).performClick()
        compose.onNodeWithTag(NewSessionTags.OPTIONS).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.ULTRAFAST).performScrollTo().performClick()

        assertEquals(listOf("type:ns-anja", "space:familie", "type:ultrafast"), calls)
    }

    @Test
    fun aGuestWithOnePrivatePlaceIsAskedNothingAboutReaders() {
        show(NewSessionState(pickers = pickers("ns-anja"), guest = true, spaces = spaces.take(1), space = spaces[0]))
        compose.onNodeWithTag(NewSessionTags.READERS).assertDoesNotExist()
    }

    @Test
    fun anUsedUpMonthAndARefusalAreSaidAboveTheFieldWithoutMoney() {
        show(
            NewSessionState(
                pickers = pickers("ultrafast"),
                guest = true,
                credit =
                    GuestCreditShare(
                        GuestCreditState.Paused,
                        312.0,
                        UsagePaceLevel.FarOver,
                        "2027-01-01T00:00:00+00:00",
                    ),
            ),
        )

        compose.onNodeWithText("Ultra-fast: paused until", substring = true).assertExists()
    }

    @Test
    fun whatGoesAlongSaysWhatItIsAndComesOffOneAtATimeOrAllAtOnce() {
        show(
            NewSessionState(
                pickers = pickers("ns-anja"),
                goesAlong =
                    listOf(
                        GoesAlongRow.Report("r1", "Trip plan", questions = 5, answered = 2),
                        GoesAlongRow.Question("q1", "Book or puzzle?", from = "Gift ideas"),
                    ),
            ),
        )

        compose.onNodeWithText("Report · 2 of 5 questions answered").assertIsDisplayed()
        compose.onNodeWithText("Question from “Gift ideas”").assertIsDisplayed()
        compose.onNodeWithText("Trip plan").performClick()
        compose.onNodeWithTag(GoesAlongTags.takeOff("q1")).performClick()
        compose.onNodeWithTag(GoesAlongTags.TAKE_ALL_OFF).performClick()
        assertEquals(listOf("open:r1", "off:q1", "off:r1,q1"), calls)
    }

    @Test
    @Config(qualifiers = "w360dp-h420dp-xhdpi", fontScale = 1.5f)
    fun whereTheRoomIsShortTheInvitationIsLeftOutWholeAndTheOptionsStay() {
        show(NewSessionState(pickers = pickers("ns-anja"), claudeSignedOut = true))

        compose.onNodeWithText("What can PAI do for you?").assertIsNotDisplayed()
        compose.onNodeWithTag(NewSessionTags.OPTIONS).assertIsDisplayed()
    }

    @Test
    fun withRoomTheInvitationStandsAboveTheBlock() {
        show(NewSessionState(pickers = pickers("ns-anja")))

        compose.onNodeWithText("What can PAI do for you?").assertIsDisplayed()
    }
}
