package com.frederikberg.pai.terminal

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.kit.api.TerminalScroll
import com.frederikberg.pai.kit.fixtures.SessionToolsFixtures
import com.frederikberg.pai.kit.live.SseRecord
import com.frederikberg.pai.kit.terminal.TerminalActivity
import com.frederikberg.pai.kit.terminal.TerminalFrameChunk
import com.frederikberg.pai.kit.terminal.TerminalPaneState
import com.frederikberg.pai.kit.terminal.TerminalState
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
class TerminalScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val sent = mutableListOf<Pair<String, Boolean>>()
    private val scrolls = mutableListOf<TerminalScroll>()
    private var accept = true

    /** The fixture's own frame, decoded the way the stream decodes it. */
    private fun frame(live: Boolean = true): TerminalFrameChunk {
        val body =
            SessionToolsFixtures.TERMINAL_STREAM
                .lines()
                .first { it.startsWith("data: ") }
                .removePrefix("data: ")
        return TerminalFrameChunk.from(SseRecord(null, "frame", body)).copy(live = live)
    }

    private fun show(live: Boolean = true) {
        val state =
            TerminalState(
                pane = TerminalPaneState.Initial.applying(frame(live)),
                connected = true,
                activity = TerminalActivity().connected(0),
            )
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TerminalScreen(
                    state = state,
                    nowMs = { 0 },
                    onSend = { data, literal ->
                        sent += data to literal
                        accept
                    },
                    onScroll = { scrolls += it },
                    onBack = {},
                )
            }
        }
    }

    @Test
    fun theCapturedPaneIsDrawnWithItsTextAndTheStatusSaysLive() {
        show()

        compose.onNodeWithText("3 tests passed", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Live").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/terminal.png")
    }

    @Test
    fun sendingSubmitsTheDraftWithAnEnterAndEmptiesTheFieldOnceTheServerTookIt() {
        show()

        compose.onNodeWithTag(TerminalTags.INPUT).performTextInput("ls")
        compose.onNodeWithTag(TerminalTags.SEND).performClick()
        compose.waitForIdle()

        assertEquals(listOf("ls\r" to false), sent)
        compose.onNodeWithText("ls").assertDoesNotExist()
    }

    @Test
    fun aRefusedSendLeavesTheDraftWhereItWas() {
        accept = false
        show()

        compose.onNodeWithTag(TerminalTags.INPUT).performTextInput("rm -i old")
        compose.onNodeWithTag(TerminalTags.SEND).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("rm -i old").assertIsDisplayed()
    }

    @Test
    fun theNewLineKeySendsTheDraftLiterallyWithTheEnterInTheSameWrite() {
        show()

        compose.onNodeWithTag(TerminalTags.INPUT).performTextInput("first")
        compose.onNodeWithTag(TerminalTags.KEY_NEW_LINE).performClick()
        compose.waitForIdle()

        assertEquals(listOf("first\r" to true), sent)
    }

    @Test
    fun theKeysSendTheirBytesAtOnceWithoutTouchingTheDraft() {
        show()

        compose.onNodeWithTag(TerminalTags.INPUT).performTextInput("keep")
        compose.onNodeWithTag(TerminalTags.KEY_UP).performClick()
        compose.onNodeWithTag(TerminalTags.KEY_LEFT).performClick()
        compose.onNodeWithTag(TerminalTags.KEY_ESCAPE).performClick()
        compose.waitForIdle()

        assertEquals(listOf("\u001B[A" to false, "\u001B[D" to false, "\u001B" to false), sent)
        compose.onNodeWithText("keep").assertIsDisplayed()
    }

    @Test
    fun anArmedControlKeyTurnsTheNextLetterIntoAChordAndNeverTypesIt() {
        show()

        compose.onNodeWithTag(TerminalTags.KEY_CONTROL).performClick()
        compose.onNodeWithTag(TerminalTags.INPUT).performTextInput("c")
        compose.waitForIdle()

        assertEquals(listOf("\u0003" to false), sent)
        compose.onNodeWithText("c").assertDoesNotExist()
    }

    @Test
    fun jumpToLiveAppearsOnlyWhileScrolledBackAndAsksTheServerForTheTail() {
        show(live = false)

        compose.onNodeWithText("Scrolled back").assertIsDisplayed()
        compose.onNodeWithTag(TerminalTags.JUMP_TO_LIVE).performClick()
        compose.onNodeWithTag(TerminalTags.SCROLL_UP).performClick()

        assertEquals(listOf(TerminalScroll.Live, TerminalScroll.Up), scrolls)
    }

    @Test
    fun aLiveScreenOffersNoJumpToLive() {
        show(live = true)

        compose.onNodeWithTag(TerminalTags.JUMP_TO_LIVE).assertDoesNotExist()
    }
}
