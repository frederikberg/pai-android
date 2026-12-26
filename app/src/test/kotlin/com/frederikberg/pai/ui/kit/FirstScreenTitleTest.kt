package com.frederikberg.pai.ui.kit

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The large title of every first screen goes with the list and comes back with it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class FirstScreenTitleTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun open(
        link: String?,
        look: () -> Unit,
    ) {
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                .putExtra(FixtureMode.EXTRA, true)
        link?.let { intent.data = Uri.parse(it) }
        ActivityScenario.launch<MainActivity>(intent).use { look() }
    }

    private fun titleHeight(title: SemanticsMatcher) =
        compose.onAllNodes(isHeading() and title).fetchSemanticsNodes().maxOfOrNull { it.boundsInRoot.height } ?: 0f

    /** Slow enough that nothing flies on after the finger is up: a fling would hide who takes what is left over. */
    private fun drag(by: Float) {
        compose.onRoot().performTouchInput {
            down(center)
            repeat(STEPS) {
                advanceEventTime(STEP_MS)
                moveBy(Offset(0f, by * height / STEPS))
            }
            advanceEventTime(REST_MS)
            up()
        }
        compose.waitForIdle()
    }

    @Test
    fun theLargeTitleComesBackOnEveryFirstScreen() {
        val stuck =
            SCREENS.filter { (link, title) ->
                var gone = false
                var back = false
                open(link) {
                    val heading = hasText(title, substring = true)
                    compose.waitUntil(10_000) { titleHeight(heading) > 0f }
                    compose.waitForIdle()
                    val full = titleHeight(heading)
                    drag(-0.3f)
                    gone = titleHeight(heading) == 0f
                    drag(0.35f)
                    back = titleHeight(heading) == full
                }
                assertTrue("the title of $title did not scroll away", gone)
                !back
            }

        assertEquals(emptyList<Pair<String?, String>>(), stuck)
    }

    @Test
    fun theSmallTitleOfTodosOpensTheSameMenu() =
        open("pai://todos") {
            compose.waitUntil(10_000) { titleHeight(hasText("Today")) > 0f }
            drag(-0.3f)

            val onScreen = SemanticsMatcher("is on screen") { it.boundsInRoot.height > 0f }
            compose.onNode(hasText("Today") and hasClickAction() and onScreen).performClick()

            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Upcoming")).fetchSemanticsNodes().isNotEmpty()
            }
        }

    private companion object {
        const val STEPS = 10
        const val STEP_MS = 40L
        const val REST_MS = 400L

        val SCREENS =
            listOf(
                null to "Good ",
                "pai://todos" to "Today",
                "pai://sessions" to "Sessions",
                "pai://notifications" to "Notifications",
                "pai://reports" to "Reports",
                "pai://alarm" to "Alarm",
                "pai://weather" to "Weather",
                "pai://usage" to "Usage",
                "pai://quickactions" to "Quick Actions",
            )
    }
}
