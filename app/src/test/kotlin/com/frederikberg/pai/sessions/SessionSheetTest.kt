package com.frederikberg.pai.sessions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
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
class SessionSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val open =
        Session(
            id = "s1",
            sessionType = "ns-waltraud",
            status = SessionStatus.Active,
            title = "Spices for the roast",
            displayState = DisplayState.Done,
            state = SessionState.Ready,
        )
    private val closed = open.copy(displayState = DisplayState.Closed, state = SessionState.Closed)

    private fun show(session: Session) =
        compose.setContent {
            PaiTheme {
                SessionActionsSheet(
                    state = SessionSheetState(session),
                    callbacks =
                        SessionSheetCallbacks(
                            onResume = { calls += "resume" },
                            onClose = { calls += "close" },
                            onDelete = { calls += "delete" },
                        ),
                    onDismiss = {},
                )
            }
        }

    @Test
    fun anOpenSessionIsClosedNotResumed() {
        show(open)

        compose.onNodeWithTag(SessionsTags.ACTION_RESUME).assertDoesNotExist()
        compose.onNodeWithTag(SessionsTags.ACTION_CLOSE).performScrollTo().performClick()
        compose.onNodeWithTag(SessionsTags.ACTION_DELETE).performScrollTo().performClick()

        assertEquals(listOf("close", "delete"), calls)
    }

    @Test
    fun aClosedSessionIsResumedNotClosed() {
        show(closed)

        compose.onNodeWithTag(SessionsTags.ACTION_CLOSE).assertDoesNotExist()
        compose.onNodeWithTag(SessionsTags.ACTION_RESUME).performScrollTo().performClick()

        assertEquals(listOf("resume"), calls)
    }

    @Test
    fun aRefusedNameStaysInTheFieldWithTheReason() {
        compose.setContent {
            PaiTheme {
                SessionRenameSheet(
                    open,
                    onRename = { title, _ ->
                        calls += title
                        "That name is too long"
                    },
                    onDismiss = { calls += "dismissed" },
                )
            }
        }

        compose.onNodeWithTag(SessionsTags.RENAME_FIELD).performTextReplacement("Roast spices")
        compose.onNodeWithTag(SessionsTags.RENAME_SAVE).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("That name is too long").assertIsDisplayed()
        compose.onNodeWithTag(SessionsTags.RENAME_FIELD).assertTextContains("Roast spices")
        assertEquals(listOf("Roast spices"), calls)
    }

    @Test
    fun onlyALockedNameCanBeHandedBack() {
        compose.setContent {
            PaiTheme { SessionRenameSheet(open, onRename = { _, _ -> null }, onDismiss = {}) }
        }

        compose.onNodeWithTag(SessionsTags.RENAME_AUTO).assertDoesNotExist()
    }
}
