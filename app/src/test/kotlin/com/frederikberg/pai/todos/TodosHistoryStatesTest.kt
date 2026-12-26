package com.frederikberg.pai.todos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.frederikberg.pai.kit.todos.HistoryFailure
import com.frederikberg.pai.kit.todos.TodoHistoryState
import com.frederikberg.pai.todos.sheet.TodoHistorySheet
import com.frederikberg.pai.todos.sheet.TodoHistoryUi
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneOffset

/** The history before there is anything to list. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class TodosHistoryStatesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun eachStateSaysWhatItIs() {
        val base =
            TodoHistoryUi(
                todoId = "t",
                title = "Zutaten für den Apfelkuchen besorgen",
                history = TodoHistoryState(),
                me = null,
                today = LocalDate.of(2026, 12, 26),
                zone = ZoneOffset.UTC,
            )
        var ui by mutableStateOf(base)
        compose.setContent { PaiTheme { TodoHistorySheet(ui, {}, {}, {}, {}) } }
        listOf(
            Triple("loading", base, "Loading"),
            Triple("empty", base.copy(history = TodoHistoryState(changes = emptyList())), "Nothing yet"),
            Triple(
                "offline",
                base.copy(history = TodoHistoryState(failure = HistoryFailure.Offline)),
                "No connection",
            ),
            Triple(
                "encrypted",
                base.copy(history = TodoHistoryState(changes = emptyList()), encrypted = true, waiting = true),
                "encrypted",
            ),
        ).forEach { (name, state, words) ->
            ui = state
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasText(words, substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            captureScreenRoboImage("build/outputs/roborazzi/todo-history-state-$name.png")
        }
    }
}
