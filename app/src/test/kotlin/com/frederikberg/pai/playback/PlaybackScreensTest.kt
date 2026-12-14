package com.frederikberg.pai.playback

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.PlaybackVoices
import com.frederikberg.pai.kit.api.PlaybackPreferences
import com.frederikberg.pai.kit.fixtures.SessionToolsFixtures
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackStatus
import com.frederikberg.pai.kit.playback.Reply
import com.frederikberg.pai.kit.playback.VoiceSampleState
import com.frederikberg.pai.kit.playback.VoicesState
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
class PlaybackScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val playing =
        PlaybackCurrent(
            "s",
            9054,
            "Both halves are done.",
            PlaybackStatus.Playing,
            positionMs = 65_000,
            durationMs = 150_000,
        )

    private val replies =
        listOf(
            Reply(9001, "The migration finished without errors."),
            Reply(9030, "Two tests failed; both are about the time zone."),
            Reply(9054, "Both halves are done."),
        )

    private val calls = mutableListOf<String>()

    private fun actions() =
        PlaybackActions(
            onToggle = { calls += "toggle" },
            onSkip = { calls += "skip $it" },
            onSeek = { calls += "seek $it" },
            onStep = { calls += "step $it" },
            onSpeed = { calls += "speed $it" },
            onAutoplay = { calls += "autoplay $it" },
            onTurnOff = { calls += "off" },
            onOpenSheet = { calls += "open" },
            onPlayReply = { calls += "play ${it.messageId}" },
            onOpenVoices = { calls += "voices" },
        )

    @Test
    fun theChipSaysListenThenTheClockWhileItPlaysThenListenAgain() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                Column {
                    ListenChipContent(ListenChipState(), onClick = { calls += "tap" })
                    ListenChipContent(ListenChipState(heard = true), onClick = {})
                    ListenChipContent(ListenChipState(playing), onClick = {})
                    ListenChipContent(ListenChipState(playing.copy(status = PlaybackStatus.Error)), onClick = {})
                }
            }
        }
        compose.onNodeWithText("Listen").assertIsDisplayed()
        compose.onNodeWithText("Listen again").assertIsDisplayed()
        compose.onNodeWithText("1:05 / 2:30").assertIsDisplayed()
        compose.onNodeWithText("Try again").assertIsDisplayed()
        compose.onAllNodesWithTag(PlaybackTags.CHIP)[0].performClick()
        assertEquals(listOf("tap"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/playback-chips.png")
    }

    @Test
    fun theBarOfASessionWithPlaybackOffDrawsNothing() {
        compose.setContent {
            PaiTheme(
                dynamicColor = false,
            ) { PlaybackBarContent(PlaybackBarState(on = false), actions()) }
        }
        compose.onAllNodesWithTag(PlaybackTags.BAR).assertCountEquals(0)
    }

    @Test
    fun theIdleBarOffersAutoplayAndTurningPlaybackOff() {
        compose.setContent {
            PaiTheme(
                dynamicColor = false,
            ) { PlaybackBarContent(PlaybackBarState(on = true), actions()) }
        }
        compose.onNodeWithText("Playback is on").assertIsDisplayed()
        compose.onNodeWithTag(PlaybackTags.BAR_TURN_OFF).performClick()
        compose.onNodeWithTag(PlaybackTags.BAR_OPEN).performClick()
        assertEquals(listOf("off", "open"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/playback-bar-idle.png")
    }

    @Test
    fun thePlayingBarNamesTheReplyAndSkipsTenSeconds() {
        compose.setContent {
            PaiTheme(
                dynamicColor = false,
            ) { PlaybackBarContent(PlaybackBarState(on = true, current = playing), actions()) }
        }
        compose.onNodeWithText("Both halves are done.").assertIsDisplayed()
        compose.onNodeWithText("1:05 / 2:30").assertIsDisplayed()
        compose.onNodeWithTag(PlaybackTags.BAR_TOGGLE).performClick()
        compose.onNodeWithContentDescription("Forward 10 seconds").performClick()
        compose.onNodeWithContentDescription("Back 10 seconds").performClick()
        assertEquals(listOf("toggle", "skip 10000", "skip -10000"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/playback-bar-playing.png")
    }

    @Test
    fun aRefusalIsShownInPlaceOfTheClock() {
        val refused = playing.copy(status = PlaybackStatus.Error, notice = "It starts over at midnight.")
        compose.setContent {
            PaiTheme(
                dynamicColor = false,
            ) { PlaybackBarContent(PlaybackBarState(on = true, current = refused), actions()) }
        }
        compose.onNodeWithText("It starts over at midnight.").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/playback-bar-refused.png")
    }

    private fun sheet(current: PlaybackCurrent? = playing) =
        PlaybackSheetState(
            sessionTitle = "Backups",
            modeOn = true,
            autoplay = false,
            current = current,
            speed = 1.25,
            replies = replies,
            heard = setOf(9001L),
        )

    @Test
    fun theSheetListsTheRepliesNewestFirstAndStepsBetweenThem() {
        compose.setContent { PaiTheme(dynamicColor = false) { PlaybackSheetContent(sheet(), actions()) } }
        compose.onNodeWithText("Playback · Backups").assertIsDisplayed()
        compose.onAllNodesWithTag(PlaybackTags.SHEET_REPLY)[0].assertIsDisplayed()
        // The reply in hand is the newest: there is no later one to step to, and an earlier one to go back to.
        compose.onNodeWithTag(PlaybackTags.SHEET_NEXT).assertIsNotEnabled()
        compose.onNodeWithTag(PlaybackTags.SHEET_PREVIOUS).performClick()
        compose.onAllNodesWithTag(PlaybackTags.SHEET_REPLY)[1].performScrollTo().performClick()
        compose.onNodeWithText("1.25×").performScrollTo().performClick()
        assertEquals(listOf("step -1", "play 9030", "speed 1.25"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/playback-sheet.png")
    }

    @Test
    fun theSheetWithNothingPlayingSaysSoAndKeepsPlayDisabled() {
        compose.setContent { PaiTheme(dynamicColor = false) { PlaybackSheetContent(sheet(current = null), actions()) } }
        compose.onNodeWithText("Nothing playing. Pick a reply below.").assertIsDisplayed()
        compose.onNodeWithTag(PlaybackTags.SHEET_TOGGLE).assertIsNotEnabled()
    }

    private val voices: PlaybackVoices =
        ContractJson.decodeFromString(PlaybackVoices.serializer(), SessionToolsFixtures.PLAYBACK_VOICES)

    @Test
    fun theVoicesPageNamesTheDefaultVoiceAndTriesTheOneHeard() {
        val state = VoicesState(voices = voices, preferences = PlaybackPreferences(null, 1.0))
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                VoicesScreen(state, { calls += "pick $it" }, { calls += "speed $it" }, { calls += "try" }, {}, {})
            }
        }
        compose.onNodeWithText("Default (Aoede, female, German (Germany))").assertIsDisplayed()
        compose.onNodeWithTag(PlaybackTags.VOICE_TRY).performClick()
        compose.onNodeWithTag(PlaybackTags.VOICE_PICKER).performClick()
        compose.onNodeWithText("Charon, male, German (Germany)").performClick()
        compose.onNodeWithText("1.5×").performClick()
        assertEquals(listOf("try", "pick de-DE-Chirp3-HD-Charon", "speed 1.5"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/playback-voices.png")
    }

    @Test
    fun aVoiceListThatCouldNotBeReadOffersAnotherTryInsteadOfWaitingForever() {
        val state = VoicesState(loadError = "HTTP 503: Service Unavailable", sample = VoiceSampleState.Idle)
        compose.setContent {
            PaiTheme(
                dynamicColor = false,
            ) { VoicesScreen(state, {}, {}, {}, { calls += "retry" }, {}) }
        }
        compose.onNodeWithText("HTTP 503: Service Unavailable").assertIsDisplayed()
        compose.onNodeWithText("Try again").performClick()
        assertEquals(listOf("retry"), calls)
    }
}
