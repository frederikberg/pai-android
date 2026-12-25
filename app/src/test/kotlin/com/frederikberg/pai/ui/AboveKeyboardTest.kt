package com.frederikberg.pai.ui

import android.content.ComponentName
import android.view.View
import android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
import android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.share.ShareActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The keyboard's height is taken off a screen once. It goes wrong in two ways that look the same to the person, a gap
 * between the message box and the keyboard: the system slides the window while the app makes room too, or the
 * navigation bar is counted both by the Scaffold and as part of the keyboard.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class AboveKeyboardTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `a Scaffold's content ends at the keyboard, and at the navigation bar without one`() {
        lateinit var view: View
        compose.runOnUiThread { compose.activity.enableEdgeToEdge() }
        compose.setContent {
            view = LocalView.current
            Scaffold { padding ->
                Box(Modifier.fillMaxSize().paddingAboveKeyboard(padding).testTag("content"))
            }
        }

        assertEquals(NAVIGATION_BAR.value, roomBelowContent(view, keyboard = 0.dp).value, 1f)
        assertEquals(KEYBOARD.value, roomBelowContent(view, keyboard = KEYBOARD).value, 1f)
    }

    @Test
    fun `the window of an activity with text fields is never slid by the system`() {
        val packages = compose.activity.packageManager
        for (activity in listOf(MainActivity::class.java, ShareActivity::class.java)) {
            val info = packages.getActivityInfo(ComponentName(compose.activity, activity), 0)
            assertEquals(activity.simpleName, SOFT_INPUT_ADJUST_RESIZE, info.softInputMode and SOFT_INPUT_MASK_ADJUST)
        }
    }

    @Test
    fun `no screen adds the keyboard's height by itself`() {
        val sources = File("src/main/kotlin").walk().filter { it.extension == "kt" }.toList()
        assertTrue("no sources under ${File(".").absolutePath}", sources.any { it.name == "MainActivity.kt" })

        val own = sources.filter { it.name != "AboveKeyboard.kt" && ADDS_KEYBOARD.containsMatchIn(it.readText()) }

        assertEquals("use Modifier.paddingAboveKeyboard(padding) in a Scaffold's content", emptyList<File>(), own)
    }

    private fun roomBelowContent(
        view: View,
        keyboard: Dp,
    ): Dp {
        val density = view.resources.displayMetrics.density
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(
                    WindowInsetsCompat.Type.navigationBars(),
                    Insets.of(0, 0, 0, (NAVIGATION_BAR.value * density).toInt()),
                ).setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, (keyboard.value * density).toInt()))
                .setVisible(WindowInsetsCompat.Type.ime(), keyboard > 0.dp)
                .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        compose.waitForIdle()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        return root.bottom - compose.onNodeWithTag("content").getUnclippedBoundsInRoot().bottom
    }

    private companion object {
        val NAVIGATION_BAR = 48.dp
        val KEYBOARD = 336.dp
        val ADDS_KEYBOARD = Regex("""\bimePadding\(|\bWindowInsets\.ime\b""")
    }
}
