package com.frederikberg.pai.composer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.share.ShareScreen
import com.frederikberg.pai.share.ShareState
import com.frederikberg.pai.share.ShareTags
import com.frederikberg.pai.share.ShareTarget
import com.frederikberg.pai.share.ShareWay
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
    fun theComposerSendsOnlyWhenThereIsSomethingAndStopsARunningTurnFromTheEmptyBox() {
        val field = TextFieldState("")
        compose.setContent {
            PaiTheme {
                val text = field.text.toString()
                ComposerBar(
                    field = field,
                    view =
                        ComposerView(
                            chips = listOf(AttachmentChip("a2", "beds.pdf", ChipState.Failed)),
                            canSend = text.isNotBlank(),
                            turnRuns = text.isBlank(),
                        ),
                    actions =
                        ComposerActions(
                            onSend = { calls += "send:$text" },
                            onStop = { calls += "stop" },
                            onRetryChip = { calls += "retry:$it" },
                        ),
                )
            }
        }
        compose.onNodeWithTag(ComposerTags.SEND).assertDoesNotExist()
        compose.onNodeWithTag(ComposerTags.STOP).performClick()
        compose.onNodeWithTag(ComposerTags.FIELD).performTextInput("the beds")
        compose.onNodeWithTag(ComposerTags.SEND).performClick()
        compose.onNodeWithText("beds.pdf").performClick()
        assertEquals(listOf("stop", "send:the beds", "retry:a2"), calls)
    }

    @Test
    fun aTapInTheMiddleOfAThumbnailOpensThePictureAndOnlyTheCrossRemovesIt() {
        compose.setContent {
            PaiTheme {
                ComposerBar(
                    TextFieldState(""),
                    ComposerView(
                        chips =
                            listOf(
                                AttachmentChip(
                                    "a1",
                                    "garden.jpg",
                                    ChipState.Ready,
                                    picture = PictureBytes(ByteArray(0)),
                                ),
                            ),
                    ),
                    ComposerActions(onOpenChip = { calls += "open:$it" }, onRemoveChip = { calls += "remove:$it" }),
                )
            }
        }
        compose.onNodeWithContentDescription("garden.jpg").performClick()
        compose.onNodeWithContentDescription("Remove garden.jpg").performClick()
        assertEquals(listOf("open:a1", "remove:a1"), calls)
    }

    @Test
    fun aClosedSessionOffersResumeInsteadOfTheComposer() {
        compose.setContent {
            PaiTheme { ResumeBar(NotDrivable.Resume, onResume = { calls += "resume" }) }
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
            PaiTheme {
                ResumeBar(NotDrivable.Resume, onResume = {}, closeNote = closeNoteText(shown))
            }
        }
        compose.onNodeWithText("Closed after sitting idle", substring = true).assertExists()
        shown = closed
        compose.onNodeWithText("This session is not running right now.").assertExists()
    }

    @Test
    fun sharingAsksWhereAndDoesItOnlyOnceAPlaceIsChosen() {
        var way by mutableStateOf(ShareWay.NewSession)
        var session by mutableStateOf<String?>(null)
        compose.setContent {
            PaiTheme {
                ShareScreen(
                    state =
                        ShareState(
                            text = "https://example.com/seed-catalogue",
                            way = way,
                            sessions = listOf(ShareTarget("s1", "Plan the garden")),
                            session = session,
                        ),
                    todoTitle = TextFieldState(""),
                    onWay = { way = it },
                    onSession = { session = it },
                    onList = {},
                    onDo = { calls += "$way:$session" },
                    onClose = {},
                )
            }
        }
        compose.onNodeWithTag(ShareTags.TODO).performClick()
        compose.onNodeWithTag(ShareTags.DO).assertIsNotEnabled()
        compose.onNodeWithTag(ShareTags.SESSION).performClick()
        compose.onNodeWithTag(ShareTags.DO).assertIsNotEnabled()
        compose.onNodeWithText("Plan the garden").performClick()
        compose.onNodeWithTag(ShareTags.DO).performClick()
        assertEquals(listOf("Session:s1"), calls)
    }
}
