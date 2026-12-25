package com.frederikberg.pai.transcript

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsNotEnabled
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
class SessionModelSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun header(modelLabel: String?) =
        SessionHeader(DisplayState.Done, null, null, modelLabel, false, 0, 0, 0, null, null)

    @Test
    fun theModelChipOpensThePickerAndNamesDefaultWhenTheSessionNamesNoModel() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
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

    private fun sheet(
        busy: Boolean = false,
        error: String? = null,
    ) = compose.setContent {
        PaiTheme(dynamicColor = false) {
            SessionModelSheet(
                models = listOf(ModelChoice("opus", "Opus"), ModelChoice("sonnet", "Sonnet")),
                selectedModel = "opus",
                thinkingLevels = emptyList(),
                selectedThinking = null,
                loaded = true,
                busy = busy,
                error = error,
                onModel = { calls += "model:$it" },
                onThinking = {},
                onDismiss = {},
            )
        }
    }

    @Test
    fun aTapOnAModelSwitchesToIt() {
        sheet()
        compose.onNodeWithTag(ModelSheetTags.model("sonnet")).performClick()
        assertEquals(listOf("model:sonnet"), calls)
    }

    @Test
    fun everyRowIsHeldWhileASwitchIsOnItsWayAndARefusalIsShownInTheSheet() {
        sheet(busy = true, error = "Couldn't switch the model: Not for this session")
        compose.onNodeWithTag(ModelSheetTags.model("sonnet")).assertIsNotEnabled()
        compose.onNodeWithTag(ModelSheetTags.ERROR).assertExists()
    }

    @Test
    fun aMovedNamesNoteShowsBesideTheCatchUpRow() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                SessionModelSheet(
                    models = listOf(ModelChoice("opus", "Opus · update to 5.6")),
                    selectedModel = "opus",
                    thinkingLevels = emptyList(),
                    selectedThinking = null,
                    loaded = true,
                    busy = false,
                    error = null,
                    onModel = { calls += "model:$it" },
                    onThinking = {},
                    onDismiss = {},
                    staleNote = "This session still runs Opus 5.5; Opus now means 5.6.",
                )
            }
        }
        compose.onNodeWithTag(ModelSheetTags.STALE_NOTE).assertExists()
        compose.onNodeWithTag(ModelSheetTags.model("opus")).performClick()
        assertEquals(listOf("model:opus"), calls)
    }
}
