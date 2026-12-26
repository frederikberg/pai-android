package com.frederikberg.pai.todos

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.ui.Look
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.robolectric.RuntimeEnvironment

/** The whole app over the sample server, opened at a link, with a picture of each stop in every look. */
@OptIn(ExperimentalRoborazziApi::class)
abstract class TodosWalk {
    @get:Rule
    val compose = createEmptyComposeRule()

    protected fun waitForTag(tag: String) =
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    protected fun waitForText(text: String) =
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    protected fun inEveryLook(
        name: String,
        link: String = "pai://todos",
        walk: (shot: (String) -> Unit) -> Unit,
    ) = Look.entries.forEach { look ->
        RuntimeEnvironment.setQualifiers("${look.size}-${if (look.dark) "night" else "notnight"}-xhdpi")
        RuntimeEnvironment.setFontScale(look.fontScale)
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                .putExtra(FixtureMode.EXTRA, true)
                .setData(Uri.parse(link))
        ActivityScenario.launch<MainActivity>(intent).use {
            waitForTag(TodosTags.PAGE)
            walk { step ->
                compose.waitForIdle()
                captureScreenRoboImage("build/outputs/roborazzi/$name-$step-${look.name.lowercase()}.png")
            }
        }
    }
}
