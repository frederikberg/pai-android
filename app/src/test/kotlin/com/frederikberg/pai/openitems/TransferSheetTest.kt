package com.frederikberg.pai.openitems

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.kit.openitems.TransferCandidate
import com.frederikberg.pai.kit.openitems.TransferTarget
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
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class TransferSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val moves = mutableListOf<Pair<TransferTarget, String>>()

    private fun show(offersNewSession: Boolean = true) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TransferSheetContent(
                    title = "Move D1",
                    candidates = listOf(TransferCandidate("s1", "Garden plan", isLive = true, isScheduled = false)),
                    offersNewSession = offersNewSession,
                    query = "",
                    onQuery = {},
                    onMove = { target, name -> moves += target to name },
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun aTapOnASessionOrOnNewSessionMovesTheItemThere() {
        show()
        compose.onNodeWithTag(TransferTags.session("s1")).performClick()
        compose.onNodeWithTag(TransferTags.NEW_SESSION).performClick()

        assertEquals(
            listOf(TransferTarget.ToSession("s1") to "Garden plan", TransferTarget.NewSession to "New session"),
            moves,
        )
    }

    @Test
    fun anItemOfTheSlotCannotBeMovedToTheSlot() {
        show(offersNewSession = false)
        compose.onNodeWithTag(TransferTags.NEW_SESSION).assertDoesNotExist()
    }
}
