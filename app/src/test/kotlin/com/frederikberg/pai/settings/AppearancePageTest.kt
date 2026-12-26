package com.frederikberg.pai.settings

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.frederikberg.pai.kit.nav.AppEntry
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.platform.ThemeChoice
import com.frederikberg.pai.ui.theme.PaiTheme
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

    private fun show(order: List<String>) {
        val arranged =
            AppOrder.arrange(
                order,
                listOf(AppRegistry.SESSIONS, AppRegistry.TODOS, AppRegistry.ALARM, AppRegistry.USAGE).map {
                    AppEntry(it)
                },
            )
        compose.setContent {
            PaiTheme {
                AppearancePage(
                    theme = ThemeChoice.System,
                    onTheme = { calls += "theme:$it" },
                    arranged = arranged,
                    refusal = null,
                    onOrder = { calls += it.joinToString(",") },
                    onBack = {},
                )
            }
        }
    }

    /** What a screen reader does instead of dragging: the handle's own "move up". */
    private fun moveUp(name: String) {
        val handle = compose.onNodeWithContentDescription("Move $name")
        val action = handle.fetchSemanticsNode().config[SemanticsActions.CustomActions].first()
        compose.runOnUiThread { action.action() }
    }

    @Test
    fun pickingAThemeApplies() {
        show(listOf(AppRegistry.TODOS, AppOrder.LINE))

        compose.onNodeWithTag(AppearanceTags.theme(ThemeChoice.Dark)).performClick()

        assertEquals(listOf("theme:Dark"), calls)
    }

    @Test
    fun anAppMovedAboveTheLineIsSavedThere() {
        show(listOf(AppRegistry.TODOS, AppOrder.LINE))

        moveUp("Sessions")

        assertEquals(listOf("todos,sessions,---,alarm,usage"), calls)
    }

    @Test
    fun aFourthAppCannotBeMovedAboveTheLine() {
        show(listOf(AppRegistry.TODOS, AppRegistry.SESSIONS, AppRegistry.ALARM, AppOrder.LINE))

        moveUp("Usage")

        assertEquals(emptyList<String>(), calls)
    }
}
