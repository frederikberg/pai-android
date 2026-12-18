package com.frederikberg.pai.composer

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.attachments.PictureTextTags
import com.frederikberg.pai.attachments.PictureTexts
import com.frederikberg.pai.attachments.SentPictureText
import com.frederikberg.pai.contract.DraftAttachment
import com.frederikberg.pai.contract.DraftAttachmentState
import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.contract.ImageTextState
import com.frederikberg.pai.contract.ReadAs
import com.frederikberg.pai.contract.TextState
import com.frederikberg.pai.kit.api.DraftAttachmentText
import com.frederikberg.pai.kit.drafts.ReadingMark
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
class PictureTextScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val row =
        DraftAttachment(
            "a1",
            "quiz.png",
            "/up/a1",
            10,
            "image/png",
            DraftAttachmentState.Stored,
            createdAt = "t",
            readAs = ReadAs.Text.raw,
            textState = TextState.Ready.raw,
            textChars = 12,
        )

    private fun composer(chips: List<AttachmentChip>) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                ComposerBar(
                    field = TextFieldState(""),
                    chips = chips,
                    marks = PromptMarksView(),
                    actions = emptyList(),
                    canSend = true,
                    onSend = {},
                    onAction = {},
                    onRemoveChip = {},
                    onRetryChip = {},
                    onFixMention = {},
                    onComplete = {},
                    onPasteImages = {},
                    onOpenChip = { calls += "open:$it" },
                )
            }
        }
    }

    @Test
    fun aPictureChipSaysHowItGoesAndOpensItsSwitchOnATap() {
        composer(
            listOf(
                AttachmentChip("a1", "quiz.png", ChipState.Ready, ReadingMark.Text, canSwitch = true),
                AttachmentChip("a2", "board.jpg", ChipState.Ready, ReadingMark.NotRead, canSwitch = true),
                AttachmentChip("a3", "plan.pdf", ChipState.Ready),
            ),
        )

        compose.onNodeWithText("quiz.png · Text").performClick()
        compose.onNodeWithText("board.jpg · Not read").assertIsDisplayed()
        compose.onNodeWithText("Could not be read as text — it goes as a picture").assertIsDisplayed()
        compose.onNodeWithText("plan.pdf").performClick()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/composer_picture_text_chips.png")

        assertEquals("a file that is no picture has no switch", listOf("open:a1"), calls)
    }

    @Test
    fun theSheetSwitchesHowThePictureGoesAndShowsTheTextThatWillBeSent() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                PictureTextSheet(
                    name = row.filename,
                    row = row,
                    textOf = { DraftAttachmentText(TextState.Ready, "Which flag sets the source port?") },
                    onSwitch = { calls += "switch:$it" },
                    onDismiss = {},
                )
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("Which flag sets the source port?").assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/composer_picture_text_sheet.png")
        compose.onNodeWithTag(PictureTextSheetTags.SWITCH).performClick()

        assertEquals(listOf("switch:false"), calls)
    }

    private val texts =
        PictureTexts(
            sent = { _, path -> if (path.endsWith("quiz.png")) ImageText(ImageTextState.Ready, "nmap -sX") else null },
            readNow = { ImageText(ImageTextState.Ready, "read now") },
        )

    @Test
    fun aPictureSentAsTextShowsTheTextTheModelGot() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                SentPictureText(texts, 7L, "/x/.claude/attachments/s/quiz.png")
            }
        }
        compose.onNodeWithText("Sent as text").assertIsDisplayed()
        compose.onNodeWithText("nmap -sX").assertIsDisplayed()
    }

    @Test
    fun aPictureSentAsAPictureReadsItsTextOnRequest() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                SentPictureText(texts, 7L, "/x/.claude/attachments/s/board.jpg")
            }
        }
        compose.onNodeWithTag(PictureTextTags.SHOW).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("read now").assertIsDisplayed()
    }
}
