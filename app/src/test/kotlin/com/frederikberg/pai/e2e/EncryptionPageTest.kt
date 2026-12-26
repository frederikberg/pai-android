package com.frederikberg.pai.e2e

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.kit.e2e.E2EProblem
import com.frederikberg.pai.kit.e2e.E2EState
import com.frederikberg.pai.kit.e2e.ServerKey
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
@Config(sdk = [35], qualifiers = "w390dp-h1000dp-xxhdpi")
class EncryptionPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    // A made-up key text in the right shape; it opens nothing.
    private val keyText = "pai-key-v1.AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA.ZmFr"

    private fun show(state: E2EState) {
        compose.setContent {
            PaiTheme {
                Column {
                    EncryptionPage(
                        state = state,
                        onCreate = { calls += "create" },
                        onEnter = { calls += "enter:$it" },
                        onCopy = { calls += "copy:$it" },
                        onSaved = { calls += "saved" },
                        onReveal = { calls += "reveal" },
                        onHide = { calls += "hide" },
                        onForget = { calls += "forget" },
                        onRetry = { calls += "retry" },
                        onTyping = {},
                    )
                }
            }
        }
    }

    @Test
    fun aNewKeyIsShownUntilThePersonSaysItIsSaved() {
        show(E2EState(server = ServerKey.Exists, onPhone = true, justCreated = keyText))
        compose.onNodeWithTag(EncryptionTags.COPY).performClick()
        compose.onNodeWithTag(EncryptionTags.DONE).assertIsNotEnabled()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e2e-new-key.png")
        compose.onNodeWithTag(EncryptionTags.SAVED).performClick()
        compose.onNodeWithTag(EncryptionTags.DONE).assertIsEnabled().performClick()
        assertEquals(listOf("copy:$keyText", "saved"), calls)
    }

    @Test
    fun anAccountWithoutAKeyOffersToMakeOne() {
        show(E2EState(server = ServerKey.None))
        compose.onNodeWithTag(EncryptionTags.CREATE).performClick()
        assertEquals(listOf("create"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e2e-none.png")
    }

    @Test
    fun aKeyMadeElsewhereIsEnteredHere() {
        show(E2EState(server = ServerKey.Exists, problem = E2EProblem.WrongCharacter))
        compose.onNodeWithTag(EncryptionTags.USE_KEY).assertIsNotEnabled()
        compose.onNodeWithTag(EncryptionTags.KEY_FIELD).performTextInput(keyText)
        compose.onNodeWithTag(EncryptionTags.PROBLEM).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e2e-enter.png")
        compose.onNodeWithTag(EncryptionTags.USE_KEY).performClick()
        assertEquals(listOf("enter:$keyText"), calls)
    }

    @Test
    fun removingTheKeyFromThisPhoneAsksFirst() {
        show(E2EState(server = ServerKey.Exists, onPhone = true, createdAt = "2026-12-18T10:00:00+00:00"))
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e2e-on-phone.png")
        compose.onNodeWithTag(EncryptionTags.FORGET).performClick()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithTag(EncryptionTags.FORGET_CONFIRM).performClick()
        assertEquals(listOf("forget"), calls)
    }

    @Test
    fun aKeyThatIsNotFinishedSaysWhyOnce() {
        show(E2EState(server = ServerKey.None, unfinished = true, problem = E2EProblem.Unreachable))
        compose.onAllNodesWithText("not ready", substring = true).assertCountEquals(1)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/e2e-unfinished.png")
        compose.onNodeWithTag(EncryptionTags.CREATE).performClick()
        assertEquals(listOf("create"), calls)
    }
}
