package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.kit.nav.AppEntry
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.platform.ThemeChoice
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
class AppearancePageTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(order: List<String> = listOf(AppRegistry.TODOS, AppOrder.LINE)) {
        val arranged =
            AppOrder.arrange(
                order,
                listOf(AppRegistry.SESSIONS, AppRegistry.TODOS, AppRegistry.USAGE).map {
                    AppEntry(it)
                },
            )
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                Column {
                    AppearancePage(
                        theme = ThemeChoice.System,
                        onTheme = { calls += "theme:$it" },
                        arranged = arranged,
                        onMoveApp = { index, up -> calls += "move:$index:$up" },
                    )
                }
            }
        }
    }

    @Test
    fun pickingAThemeApplies() {
        show()

        compose.onNodeWithTag(AppearanceTags.theme(ThemeChoice.Dark)).performClick()

        assertEquals(listOf("theme:Dark"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/settings-appearance.png")
    }

    @Test
    fun appsMoveByTheirPlaceOnScreenAndTheEndsCannotMoveOutward() {
        show()

        // On screen: todos (above the line), then sessions and usage in the default order.
        compose.onNodeWithTag(AppearanceTags.moveUp(AppRegistry.TODOS)).assertIsNotEnabled()
        compose.onNodeWithTag(AppearanceTags.moveDown(AppRegistry.USAGE)).assertIsNotEnabled()
        compose.onNodeWithTag(AppearanceTags.moveUp(AppRegistry.SESSIONS)).performClick()
        compose.onNodeWithTag(AppearanceTags.moveDown(AppRegistry.TODOS)).performClick()

        assertEquals(listOf("move:1:true", "move:0:false"), calls)
    }
}
