package com.frederikberg.pai.openitems

import android.content.Intent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.start.StartTags
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Open items app on canned data: it draws completely from the REST answers, with no stream. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class OpenItemsFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun waitForTag(tag: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty()
        }

    private fun waitForText(text: String) =
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }

    @Test
    fun theTileOpensTheListWithTheFixtureDecisionAndSuggestionAndAPickGoesToTheServer() {
        val intent =
            Intent(
                ApplicationProvider.getApplicationContext(),
                MainActivity::class.java,
            ).putExtra(FixtureMode.EXTRA, true)
        ActivityScenario.launch<MainActivity>(intent).use {
            waitForTag(StartTags.tile(AppRegistry.OPEN_ITEMS))
            compose.onNodeWithTag(StartTags.tile(AppRegistry.OPEN_ITEMS)).performClick()

            waitForText("NEEDS YOU · 1")
            waitForText("YOU COULD · 1")
            waitForText("Plant the tomatoes this week?")

            val graph = ApplicationProvider.getApplicationContext<PaiApp>().currentGraph()
            compose.onNodeWithTag("open-item-D1-option-yes").performClick()
            waitForText("Picked: yes · not in your message yet")
            compose.waitUntil(timeoutMillis = 10_000) {
                graph.httpClient.interceptors
                    .filterIsInstance<com.frederikberg.pai.kit.fixtures.FixtureInterceptor>()
                    .single()
                    .requests
                    .contains("PUT /api/open-items/${Fixtures.OPEN_ITEM}/pick")
            }
        }
    }
}
