package com.frederikberg.pai.sessions

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
class SessionModelSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun sheet(
        busy: Boolean = false,
        error: String? = null,
    ) = compose.setContent {
        PaiTheme {
            SessionModelSheet(
                sections = listOf(ModelChoice("opus", "Opus"), ModelChoice("sonnet", "Sonnet")).asSection(),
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
            PaiTheme {
                SessionModelSheet(
                    sections = listOf(ModelChoice("opus", "Opus · update to 5.6")).asSection(),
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

    @Test
    fun aGroupedPickerNamesTheMistralGroupAndAGroupThatIsNotOnOfferCannotBeTapped() {
        compose.setContent {
            PaiTheme {
                SessionModelSheet(
                    sections =
                        listOf(
                            ChoiceSection(listOf(ModelChoice("opus", "Opus")), "Claude", "Claude plan"),
                            ChoiceSection(
                                listOf(
                                    ModelChoice("vibe:large", "Mistral Large 4", unavailable = true),
                                    ModelChoice(
                                        "vibe:flash",
                                        "Mistral 5 Flash (Preview)",
                                        about = "Preview model: Mistral may use what you send to improve its models.",
                                        unavailable = true,
                                    ),
                                ),
                                "Mistral",
                                "Mistral plan",
                                note = "The guests’ Mistral share is used up until Friday",
                            ),
                        ),
                    selectedModel = "opus",
                    thinkingLevels = emptyList(),
                    selectedThinking = null,
                    loaded = true,
                    busy = false,
                    error = null,
                    onModel = { calls += "model:$it" },
                    onThinking = {},
                    onDismiss = {},
                )
            }
        }

        compose.onNodeWithTag(ModelSheetTags.GROUP_NOTE).assertExists()
        compose.onNodeWithTag(ModelSheetTags.model("vibe:large")).performClick()
        compose.onNodeWithTag(ModelSheetTags.model("opus")).performClick()
        assertEquals(listOf("model:opus"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/model-sheet-guest-mistral.png")
    }
}
