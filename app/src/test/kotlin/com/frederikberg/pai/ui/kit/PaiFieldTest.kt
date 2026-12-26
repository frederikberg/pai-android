package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class PaiFieldTest {
    @get:Rule
    val compose = createComposeRule()

    /** A PIN repeated, an address half written: the complaint comes and goes between two letters. */
    @Test
    fun `an error that comes and goes while typing leaves the field in focus with its text`() {
        var typed = ""
        compose.setContent {
            val state = rememberTextFieldState()
            typed = state.text.toString()
            PaiTheme {
                PaiField(
                    state,
                    "Name",
                    Modifier.testTag("field"),
                    error = "Too short".takeIf { state.text.length in 1..2 },
                )
            }
        }

        compose.onNodeWithTag("field").performClick()
        "abcd".forEach {
            compose.onNodeWithTag("field").performTextInput(it.toString())
            compose.onNodeWithTag("field").assertIsFocused()
        }

        assertEquals("abcd", typed)
    }
}
