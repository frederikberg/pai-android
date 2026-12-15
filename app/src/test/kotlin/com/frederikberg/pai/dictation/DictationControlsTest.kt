package com.frederikberg.pai.dictation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.composer.ComposerBar
import com.frederikberg.pai.composer.ComposerTags
import com.frederikberg.pai.composer.PromptMarksView
import com.frederikberg.pai.kit.dictation.DictationPhase
import com.frederikberg.pai.kit.dictation.DictationState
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
class DictationControlsTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    /** The composer of [KEY] as the session screen draws it, with dictation in [state]. */
    private fun composer(state: androidx.compose.runtime.State<DictationState>) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                val dictation =
                    composerDictationOf(
                        state.value,
                        KEY,
                        onStart = { calls += "start" },
                        onStop = { calls += "stop" },
                        onToggleMute = { calls += "mute" },
                    )
                Column {
                    ComposerBar(
                        field = TextFieldState("fix the bug stt-rec: and add a test"),
                        chips = emptyList(),
                        marks = PromptMarksView(),
                        actions = emptyList(),
                        canSend = !dictation.ownsDraft,
                        onSend = { calls += "send" },
                        onAction = {},
                        onRemoveChip = {},
                        onRetryChip = {},
                        onFixMention = {},
                        onComplete = {},
                        onPasteImages = {},
                        dictation = dictation,
                    )
                }
            }
        }
    }

    @Test
    fun aRecordingComposerStopsFromItsMicrophoneAndOffersMuteInsteadOfSend() {
        val state = mutableStateOf(DictationState(KEY, DictationPhase.Recording))
        composer(state)
        compose.onNodeWithTag(ComposerTags.SEND).assertDoesNotExist()
        compose.onNodeWithTag(DictationTags.STATUS).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/dictation-recording.png")
        compose.onNodeWithTag(DictationTags.MUTE).performClick()
        compose.onNodeWithTag(DictationTags.MIC).performClick()

        state.value = DictationState(KEY, DictationPhase.Finishing)
        compose.waitForIdle()
        compose.onNodeWithTag(ComposerTags.SEND).assertIsNotEnabled()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/dictation-finishing.png")

        assertEquals(listOf("mute", "stop"), calls)
    }

    @Test
    fun aTakeInAnotherComposerLeavesThisMicrophoneUnavailable() {
        composer(mutableStateOf(DictationState("another-session", DictationPhase.Recording)))
        compose.onNodeWithTag(DictationTags.MIC).assertIsNotEnabled()
        compose.onNodeWithTag(DictationTags.STATUS).assertDoesNotExist()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/dictation-elsewhere.png")
    }

    private companion object {
        const val KEY = "00000000-0000-4000-8000-0000000000a1"
    }
}
