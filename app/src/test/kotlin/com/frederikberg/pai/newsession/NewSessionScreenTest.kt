package com.frederikberg.pai.newsession

import androidx.compose.material3.Text
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.composer.GuestSpace
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.drafts.DraftEntry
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
                    onLeaveOut = { calls += "leave:${it.id}" },
                )
            }
        }

    @Test
    fun theOwnerChoosesAKindAFolderAndMemory() {
        show(NewSessionState(pickers = pickers("ns-anja"), claudeSignedOut = true))

        compose.onNodeWithTag(NewSessionTags.CLAUDE_BANNER).assertExists()
        compose.onNodeWithTag(NewSessionTags.MODEL).assertDoesNotExist()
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

        compose.onNodeWithText("Everyone in Familie can read this chat").assertIsDisplayed()
        compose.onNodeWithTag(NewSessionTags.space("anja")).performClick()
        assertEquals(listOf("space:anja"), calls)
        compose.onNodeWithTag(NewSessionTags.OPTIONS).performScrollTo().performClick()
        compose.onNodeWithTag(NewSessionTags.FOLDER).assertExists()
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

        compose.onNodeWithText("Ultra-fast is paused until", substring = true).assertExists()
    }

    @Test
    fun whatTheSessionTakesOverCanBeLeftOut() {
        show(
            NewSessionState(
                pickers = pickers("ns-anja"),
                takeOver = listOf(TakeOverRow("r1", "Trip plan", isReport = true)),
            ),
        )

        compose.onNodeWithText("Trip plan").assertIsDisplayed()
        compose.onNodeWithText("Leave out").performClick()
        assertEquals(listOf("leave:r1"), calls)
    }
}
