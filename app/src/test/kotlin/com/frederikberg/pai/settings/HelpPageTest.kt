package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.HelpDocument
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.fixtures.SettingsFixtures
import com.frederikberg.pai.kit.settings.HelpState
import com.frederikberg.pai.kit.settings.HelpStore
import com.frederikberg.pai.kit.stores.Capabilities
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class HelpPageTest {
    @get:Rule
    val compose = createComposeRule()

    private val document = ContractJson.decodeFromString(HelpDocument.serializer(), SettingsFixtures.HELP)
    private val guest = Capabilities(UserRole.Guest)

    @Test
    fun aGuestReadsEverySectionAndCanOpenTheGuide() {
        var opened = 0
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    HelpPage(
                        state = HelpState(document = document),
                        sections = HelpStore.sections(document.sections, guest),
                        onShowGuide = { opened++ },
                        onRetry = {},
                    )
                }
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/settings-help.png")

        compose.onNodeWithTag(HelpTags.SHOW_GUIDE).performClick()
        assertEquals(1, opened)
        compose.onNodeWithTag(HelpTags.section("sessions")).assertIsDisplayed()
    }

    @Test
    fun theGuideStepsToItsEndAndSkipEndsItAnywhere() {
        var done = 0
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                WelcomeGuideCards(document.guide, onDone = { done++ })
            }
        }
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/welcome-guide-first.png")
        repeat(document.guide.size - 1) { compose.onNodeWithTag(WelcomeGuideTags.NEXT).performClick() }
        compose.waitForIdle()
        compose.onNodeWithText(document.guide.last().title).assertIsDisplayed()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/welcome-guide-last.png")
        assertEquals(0, done)

        compose.onNodeWithTag(WelcomeGuideTags.NEXT).performClick()
        assertEquals(1, done)
        compose.onNodeWithTag(WelcomeGuideTags.SKIP).performClick()
        assertEquals(2, done)
    }

    @Test
    fun theLockSymbolIsDrawnAndAnUnknownOneIsNot() {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                Column {
                    Box(Modifier.testTag("lock")) { HelpSymbol("lock") }
                    Box(Modifier.testTag("unknown")) { HelpSymbol("no-such-symbol") }
                }
            }
        }
        assertTrue(compose.onNodeWithTag("lock").getBoundsInRoot().height > 0.dp)
        assertEquals(0.dp, compose.onNodeWithTag("unknown").getBoundsInRoot().height)
    }
}
