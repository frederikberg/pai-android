package com.frederikberg.pai.todos

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.FixtureMode
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.ui.Look
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Todos app over the sample server, as a person walks through it, with a picture of each stop in every look. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TodosFlowTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private fun waitForTag(tag: String) =
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForText(text: String) =
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }

    private fun inEveryLook(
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

    @Test
    fun todayItsDeskAndGoTo() =
        inEveryLook("todos") { shot ->
            waitForTag(TodosTags.DESK)
            waitForText("Brot vom")
            shot("today")
            compose.onNodeWithTag(TodosTags.DESK).performClick()
            waitForText("Vormittag")
            shot("desk")
        }

    @Test
    fun addingSaysWhatItWillSaveAndStaysOpen() =
        inEveryLook("todos-add", "pai://todos/add") { shot ->
            waitForTag(TodosTags.ADD_FIELD)
            compose.onNodeWithTag(TodosTags.ADD_FIELD).performTextInput("Brot")
            compose.onNodeWithTag(TodosTags.ADD_SEND).performClick()
            waitForText("Added")
            compose.onNodeWithTag(TodosTags.ADD_FIELD).performTextInput("Milch und Eier morgen #einkauf")
            waitForText("Tomorrow")
            shot("line")
            compose.onNodeWithTag(TodosTags.ADD_FULL).performClick()
            shot("full")
            compose.onNodeWithTag(TodosTags.ADD_SEND).performClick()
        }

    @Test
    fun severalAreChosenAndMovedAtOnce() =
        inEveryLook("todos-select", "https://pai.frederikberg.com/apps/todos/l/${TodosFixtures.HOUSEHOLD}") { shot ->
            waitForTag(TodosTags.row(TodosFixtures.TODO_PLANTS))
            compose.onNodeWithTag(TodosTags.row(TodosFixtures.TODO_PLANTS)).performTouchInput { longClick() }
            waitForTag(TodosTags.SELECTION)
            shot("chosen")
            compose.onNodeWithTag(TodosTags.bulk("When")).performClick()
            waitForText("No date")
            shot("when")
        }

    private fun choose(field: String) {
        waitForTag(TodosTags.field(field))
        compose.onNodeWithTag(TodosTags.field(field)).performScrollTo().performClick()
    }

    @Test
    fun oneTodoWithItsFieldsAndTheirSheets() =
        inEveryLook("todo", "https://pai.frederikberg.com/apps/todos/t/24") { shot ->
            waitForTag(TodosTags.field("tags"))
            waitForText("Grundsteuerbescheid.pdf")
            shot("fields")
            choose("more")
            shot("more")
            choose("when")
            waitForText("No date")
            shot("when")
            compose.onNodeWithTag(TodosTags.PICK_DONE).performClick()
            choose("deadline")
            waitForText("Shows in Today")
            shot("deadline")
            compose.onNodeWithTag(TodosTags.PICK_DONE).performClick()
            choose("reminder")
            waitForText("Add a reminder")
            shot("remind")
            // The sample server remembers what an earlier look did.
            if (compose.onAllNodes(hasText("On the day")).fetchSemanticsNodes().isNotEmpty()) {
                compose.onAllNodes(hasText("On the day"))[0].performClick()
            }
            shot("reminders")
        }

    @Test
    fun repeatHorizonTagsAndTheMenu() =
        inEveryLook("todo-pick", "https://pai.frederikberg.com/apps/todos/t/33") { shot ->
            choose("repeat")
            waitForTag(TodosTags.REPEAT_OWN)
            shot("repeat")
            compose.onNodeWithTag(TodosTags.REPEAT_OWN).performScrollTo().performClick()
            waitForText("counts from")
            compose.onNodeWithTag(TodosTags.PICK_DONE).performClick()
            choose("horizon")
            waitForText("No hurry")
            shot("horizon")
            compose.onNodeWithText("Meant for this week", substring = true).performClick()
            choose("tags")
            waitForTag(TodosTags.TAG_FIELD)
            shot("tags")
            compose.onNodeWithTag(TodosTags.PICK_DONE).performClick()
            waitForTag(TodosTags.SHEET_MORE)
            compose.onNodeWithTag(TodosTags.SHEET_MORE).performClick()
            waitForTag(TodosTags.action("Delete"))
            shot("menu")
        }

    @Test
    fun threeSubtasksOneAfterTheOtherAndTheDescription() =
        inEveryLook("todo-sub", "https://pai.frederikberg.com/apps/todos/t/27") { shot ->
            waitForText("Butter")
            shot("subtasks")
            compose.onNodeWithTag(TodosTags.ADD_SUBTASK).performScrollTo().performClick()
            listOf("Mehl", "Eier", "Puderzucker").forEach { title ->
                compose.onNodeWithTag(TodosTags.SUBTASK_FIELD).performTextInput(title)
                compose.onNodeWithTag(TodosTags.SUBTASK_FIELD).performImeAction()
                waitForText(title)
                compose.onNodeWithTag(TodosTags.SUBTASK_FIELD).assertIsDisplayed()
            }
            shot("three-more")
            compose.onNodeWithTag(TodosTags.DESCRIPTION).performScrollTo().performClick()
            waitForTag(TodosTags.DESCRIPTION_FIELD)
            compose.onNodeWithTag(TodosTags.DESCRIPTION_FIELD).performTextReplacement("Zimt nicht vergessen.")
            waitForText("Saved")
            shot("description")
            compose.onNodeWithTag(TodosTags.DESCRIPTION_DONE).performClick()
            waitForText("Zimt nicht vergessen.")
        }
}
