package com.frederikberg.pai.todos

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What happened to a todo, opened from its menu, over the sample server. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TodosHistoryFlowTest : TodosWalk() {
    private fun openHistory() {
        compose.onNodeWithTag(TodosTags.SHEET_MORE).performClick()
        waitForTag(TodosTags.action("History"))
        compose.onNodeWithTag(TodosTags.action("History")).performScrollTo().performClick()
        waitForTag(TodosTags.HISTORY)
    }

    @Test
    fun aPastOfSeveralHandsAndTakingBack() =
        inEveryLook("todo-history", "https://pai.frederikberg.com/apps/todos/t/24") { shot ->
            waitForTag(TodosTags.field("tags"))
            openHistory()
            waitForText("Renamed from")
            shot("list")
            // The newest one still stands as it was left; an older one was written over.
            compose.onNodeWithTag(TodosTags.undo(change(3))).performScrollTo().performClick()
            waitForText("changed again later")
            shot("refused")
        }

    @Test
    fun aRenameAndATickAppearWithUndo() =
        inEveryLook("todo-history-live", "https://pai.frederikberg.com/apps/todos/t/27") { shot ->
            waitForTag(TodosTags.TITLE)
            compose.onNodeWithTag(TodosTags.TITLE).performTextReplacement("Zutaten holen")
            compose.onNodeWithTag(TodosTags.TITLE).performImeAction()
            waitForText("Undo")
            openHistory()
            waitForText("to “Zutaten holen”")
            shot("renamed")
            compose.onAllNodes(hasText("Undo"))[0].performClick()
            waitForText("This took an earlier change back.")
            shot("undone")
            waitForText("Taken back since.")
        }

    private fun change(number: Int) = "00000000-0000-4000-8000-%012x".format(0xfd0000 + number)
}
