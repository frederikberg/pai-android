package com.frederikberg.pai.quickactions

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.quickactions.LinkTile
import com.frederikberg.pai.kit.quickactions.Placement
import com.frederikberg.pai.kit.quickactions.QuickActionArrangement
import com.frederikberg.pai.ui.recordScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class QuickActionsScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val arrangement =
        QuickActionArrangement.Standard.withLink(
            LinkTile("r", "Rezepte", "https://example.org", "restaurant_menu", "Rose"),
        )
    private val callbacks = QuickActionsCallbacks({}, { _, _ -> }, { _, _ -> }, {}, {}, {})

    @Test
    fun tiles() {
        compose.recordScreen("quickactions") {
            QuickActionsScreen(
                grid = arrangement.items(Placement.Grid),
                more = arrangement.items(Placement.More),
                tileNames = "Ultra-fast, New todo, Alarm",
                callbacks = callbacks,
                lines =
                    mapOf(
                        AppRegistry.TODOS to StatusLine(StatusPart.TodosToday(5), StatusPart.TodosLate(1)),
                        AppRegistry.ALARM to StatusLine(StatusPart.Words("Tomorrow 07:00")),
                        AppRegistry.WEATHER to StatusLine(StatusPart.Degrees(4), StatusPart.Words("light rain")),
                    ),
            )
        }
    }

    @Test
    fun edit() {
        compose.recordScreen("quickactions-edit") {
            QuickActionsEditScreen(arrangement, { true }, { _, _ -> }, {}, {}, {}, {}, {})
        }
    }

    @Test
    fun link() {
        compose.recordScreen("quickactions-link") {
            LinkSheet(arrangement.links.single(), {}, {}, {})
        }
    }
}
