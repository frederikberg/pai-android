package com.frederikberg.pai.transcript

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class ModelChipTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun header(modelLabel: String?) =
        SessionHeader(DisplayState.Done, null, null, modelLabel, false, 0, 0, 0, null, null)

    @Test
    fun theModelChipOpensThePickerAndNamesDefaultWhenTheSessionNamesNoModel() {
        compose.setContent {
            PaiTheme {
                SessionHeaderStrip(header(null), dot = {}, usage = {}, onModel = { calls += "open" })
            }
        }
        compose
            .onNodeWithTag(
                SessionBannerTags.MODEL,
            ).assertContentDescriptionContains("Default", substring = true)
            .performClick()
        assertEquals(listOf("open"), calls)
    }
}
