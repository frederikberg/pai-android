package com.frederikberg.pai.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.core.app.ActivityScenario
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.robolectric.RuntimeEnvironment

/** What a screen is recorded in: both modes on a usual phone, and large text on a narrow one. */
enum class Look(
    val dark: Boolean,
    val fontScale: Float,
    val size: String,
) {
    Light(dark = false, fontScale = 1f, size = "w412dp-h915dp"),
    Dark(dark = true, fontScale = 1f, size = "w412dp-h915dp"),
    Large(dark = false, fontScale = 1.5f, size = "w360dp-h800dp"),
}

/**
 * Records [content] in the app's theme as `build/outputs/roborazzi/<name>-light.png`, `-dark.png` and `-large.png`,
 * with whatever sheet, menu or dialog is open over it. The rule is `createEmptyComposeRule()`: each look gets an
 * activity of its own, so its size and text size reach other windows too. [prepare] brings the picture about (opens a
 * menu, scrolls) and runs in every look.
 */
@OptIn(ExperimentalRoborazziApi::class)
fun ComposeTestRule.recordScreen(
    name: String,
    looks: List<Look> = Look.entries,
    prepare: ComposeTestRule.() -> Unit = {},
    /** For a page taller than a phone, to be looked through in one picture. */
    heightDp: Int? = null,
    content: @Composable () -> Unit,
) {
    looks.forEach { look ->
        val size = heightDp?.let { look.size.substringBefore("-h") + "-h${it}dp" } ?: look.size
        RuntimeEnvironment.setQualifiers("$size-${if (look.dark) "night" else "notnight"}-xhdpi")
        RuntimeEnvironment.setFontScale(look.fontScale)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.enableEdgeToEdge()
                activity.setContent { PaiTheme(darkTheme = look.dark, content = content) }
            }
            waitForIdle()
            prepare()
            waitForIdle()
            captureScreenRoboImage("build/outputs/roborazzi/$name-${look.name.lowercase()}.png")
        }
    }
}
