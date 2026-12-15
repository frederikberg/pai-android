package com.frederikberg.pai.composer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.SkillMentions
import com.frederikberg.pai.kit.drafts.DraftEntry
import com.frederikberg.pai.newsession.NewSessionScreen
import com.frederikberg.pai.newsession.NewSessionState
import com.frederikberg.pai.newsession.NewSessionTags
import com.frederikberg.pai.share.ShareScreen
import com.frederikberg.pai.share.ShareState
import com.frederikberg.pai.share.ShareTags
import com.frederikberg.pai.share.ShareTarget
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
class ComposeScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    @Test
    fun theComposerSendsOnlyWhenThereIsSomethingAndMarksWhatThePromptAsks() {
        val field = TextFieldState("")
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                val text = field.text.toString()
                ComposerBar(
                    field = field,
                    chips =
                        listOf(
                            AttachmentChip("a1", "garden.jpg", ChipState.Ready),
                            AttachmentChip("a2", "beds.pdf", ChipState.Failed),
                        ),
                    marks =
                        PromptMarksView(
                            builtinCommand = null,
                            mentions = SkillMentions.find(text, listOf("plan")),
                            keywords = emptyList(),
                        ),
                    actions = listOf(ComposerAction.Photo, ComposerAction.UndoSend),
                    canSend = text.isNotBlank(),
                    onSend = { calls += "send:$text" },
                    onAction = { calls += "action:$it" },
                    onRemoveChip = { calls += "remove:$it" },
                    onRetryChip = { calls += "retry:$it" },
                    onFixMention = {},
                    onComplete = {},
                    onPasteImages = {},
                )
            }
        }
        compose.onNodeWithTag(ComposerTags.SEND).assertIsNotEnabled()
        compose.onNodeWithTag(ComposerTags.FIELD).performTextInput("/plan the beds")
        compose.onNodeWithTag(ComposerTags.SEND).assertIsEnabled().performClick()
        compose.onNodeWithText("▶ /plan").assertExists()
        compose.onNodeWithText("beds.pdf, not uploaded: goes with the message").performClick()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/composer.png")
        assertEquals(listOf("send:/plan the beds", "retry:a2"), calls)
    }

    @Test
    fun thePlusMenuOffersThePlaybackSwitchOnlyWhereThereIsASessionAndNamesWhatItDoes() {
        var playbackOn by mutableStateOf<Boolean?>(null)
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                ComposerBar(
                    field = TextFieldState(""),
                    chips = emptyList(),
                    marks = PromptMarksView(),
                    actions = listOf(ComposerAction.Photo),
                    canSend = false,
                    onSend = {},
                    onAction = {},
                    onRemoveChip = {},
                    onRetryChip = {},
                    onFixMention = {},
                    onComplete = {},
                    onPasteImages = {},
                    playbackOn = playbackOn,
                    onTogglePlayback = { calls += "toggle" },
                )
            }
        }
        compose.onNodeWithTag(ComposerTags.MENU).performClick()
        compose.onNodeWithTag(ComposerTags.PLAYBACK).assertDoesNotExist()
        compose.onNodeWithText("Photo or video").performClick()

        playbackOn = false
        compose.onNodeWithTag(ComposerTags.MENU).performClick()
        compose.onNodeWithText("Turn on playback").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/composer_menu_playback.png")
        compose.onNodeWithTag(ComposerTags.PLAYBACK).performClick()

        playbackOn = true
        compose.onNodeWithTag(ComposerTags.MENU).performClick()
        compose.onNodeWithText("Turn off playback").assertExists()
        compose.onNodeWithTag(ComposerTags.PLAYBACK).performClick()
        assertEquals(listOf("toggle", "toggle"), calls)
    }

    @Test
    fun aClosedSessionOffersResumeInsteadOfTheComposer() {
        compose.setContent {
            PaiTheme(dynamicColor = false) { ResumeBar(NotDrivable.Resume, onResume = { calls += "resume" }) }
        }
        compose.onNodeWithText("Resume here").performClick()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/composer_resume.png")
        assertEquals(listOf("resume"), calls)
    }

    @Test
    fun theResumeBarSaysWhyAndWhenAClosedSessionClosedAndKeepsTheOldLineWithoutIt() {
        val closed =
            com.frederikberg.pai.contract.Session(
                id = "c",
                sessionType = "home",
                status = com.frederikberg.pai.contract.SessionStatus.Active,
                state = com.frederikberg.pai.contract.SessionState.Closed,
            )
        var shown by mutableStateOf(closed.copy(closedAt = "2026-12-15T14:12:00+00:00", closeReason = "idle"))
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                ResumeBar(NotDrivable.Resume, onResume = {}, closeNote = closeNoteText(shown))
            }
        }
        compose.onNodeWithText("Closed after sitting idle", substring = true).assertExists()
        shown = closed
        compose.onNodeWithText("This session is not running right now.").assertExists()
    }

    @Test
    fun theNewSessionScreenShowsTheChoicesAndWarnsWhenClaudeCannotStart() {
        val pickers =
            NewSessionRules.pickers(
                DraftEntry(sessionType = "home"),
                listOf(SessionType("home", "Home", "home"), SessionType("fast", "Fast", "bolt")),
                null,
                noMemory = false,
            )
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                NewSessionScreen(
                    state = NewSessionState(pickers = pickers, claudeSignedOut = true),
                    onBack = {},
                    onType = { calls += "type:$it" },
                    onModel = {},
                    onThinking = {},
                    onNoMemory = { calls += "no-memory:$it" },
                    onPickFolder = { calls += "folder" },
                    usageBadge = {},
                    composer = { Text("composer") },
                )
            }
        }
        compose.onNodeWithTag(NewSessionTags.CLAUDE_BANNER).assertExists()
        compose.onNodeWithText("Fast").performClick()
        compose.onNodeWithTag(NewSessionTags.FOLDER).performClick()
        compose.onNodeWithTag(NewSessionTags.NO_MEMORY).performClick()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/new_session.png")
        assertEquals(listOf("type:fast", "folder", "no-memory:true"), calls)
    }

    @Test
    fun sharingOffersANewSessionAndTheSessionsToPutItIn() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                ShareScreen(
                    state =
                        ShareState(
                            text = "https://example.com/seed-catalogue",
                            fileCount = 2,
                            sessions =
                                listOf(
                                    ShareTarget("s1", "Plan the garden"),
                                    ShareTarget("s2", "Compare train tickets"),
                                ),
                        ),
                    onPick = { calls += "pick:${it?.id}" },
                    onClose = {},
                )
            }
        }
        compose.onNodeWithText("2 files", substring = true).assertExists()
        compose.onNodeWithText("Plan the garden").performClick()
        compose.onNodeWithTag(ShareTags.NEW_SESSION).performClick()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/share.png")
        assertEquals(listOf("pick:s1", "pick:null"), calls)
    }
}
