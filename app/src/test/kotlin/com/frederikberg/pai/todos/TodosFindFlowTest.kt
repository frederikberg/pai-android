package com.frederikberg.pai.todos

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.todos.calendar.CalendarTags
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Finding todos and arranging lists, tags and views, as a person walks through it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TodosFindFlowTest : TodosWalk() {
    private fun tap(tag: String) {
        waitForTag(tag)
        compose.onNodeWithTag(tag).performClick()
    }

    /** Presses what may stand below the fold of a page or a sheet. */
    private fun reach(tag: String) {
        waitForTag(tag)
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun settings(page: String) {
        tap(TodosTags.MORE)
        waitForText("Todos settings")
        compose.onNodeWithText("Todos settings").performClick()
        reach(TodosTags.settings(page))
    }

    @Test
    fun goingToTheDaysAndTheLogbook() =
        inEveryLook("todos-find", "pai://todos/goto") { shot ->
            waitForTag(TodosTags.GO_TO)
            waitForText("Südtirol-Reise")
            shot("go-to")
            compose.onNodeWithTag(TodosTags.GO_TO_FIELD).performTextInput("bal")
            shot("go-to-typed")
            compose.onNodeWithTag(TodosTags.GO_TO_FIELD).performTextClearance()
            reach(TodosTags.page("v/${TodosFixtures.VIEW_UPCOMING}"))
            waitForText("days late")
            shot("upcoming")
            compose.onNodeWithText("Upcoming").performClick()
            reach(TodosTags.page("v/${TodosFixtures.VIEW_LOGBOOK}"))
            waitForText("Dankeskarte")
            shot("logbook")
            compose.onNodeWithText("Logbook").performClick()
            reach(TodosTags.NEW_LIST)
            waitForTag(TodosTags.NAME)
            compose.onNodeWithTag(TodosTags.NAME).performTextInput("Putzplan")
            compose.onNodeWithTag(TodosTags.PICK_DONE).performClick()
            waitForText("Putzplan")
            compose.onNodeWithTag(TodosTags.NAME).assertDoesNotExist()
            shot("new-list")
        }

    @Test
    fun searching() =
        inEveryLook("todos-search", "pai://todos") { shot ->
            compose
                .onNode(
                    androidx.compose.ui.test
                        .hasContentDescription("Search"),
                ).performClick()
            waitForText("Recent")
            shot("before")
            compose.onNodeWithTag(TodosTags.SEARCH_FIELD).performTextInput("Rezept")
            waitForText("Zutaten")
            shot("found")
            compose.onNodeWithTag(TodosTags.SEARCH_FIELD).performTextClearance()
            compose.onNodeWithTag(TodosTags.SEARCH_FIELD).performTextInput("Balk")
            waitForText("Garten & Balkon")
            shot("places")
        }

    @Test
    fun settingsPages() =
        inEveryLook("todos-settings") { shot ->
            tap(TodosTags.MORE)
            waitForText("Todos settings")
            compose.onNodeWithText("Todos settings").performClick()
            waitForTag(TodosTags.settings("general"))
            shot("home")
            listOf("general", "reminders", "help").forEach { page ->
                reach(TodosTags.settings(page))
                compose.waitForIdle()
                if (page == "general") waitForText("Time zone")
                if (page == "reminders") waitForText("15 minutes before")
                shot(page)
                if (page == "reminders") {
                    compose.onNodeWithText("15 minutes before").performClick()
                    waitForTag(TodosTags.PICK_DONE)
                    shot("reminder")
                    compose.onNodeWithTag(TodosTags.PICK_DONE).performClick()
                    compose.waitForIdle()
                }
                compose
                    .onNode(
                        androidx.compose.ui.test
                            .hasContentDescription("Back"),
                    ).performClick()
            }
        }

    @Test
    fun aListIsSharedOnlyWithTheButtonThatNamesThePerson() =
        inEveryLook("todos-lists") { shot ->
            settings("lists")
            waitForText("Einkaufsliste")
            shot("all")
            compose.onNodeWithText("Haushalt").performClick()
            waitForText("belongs to Korbinian")
            shot("theirs")
            compose
                .onNode(
                    androidx.compose.ui.test
                        .hasContentDescription("Back"),
                ).performClick()
            compose.onNodeWithText("Einkaufsliste").performScrollTo().performClick()
            waitForTag(TodosTags.ARCHIVE)
            shot("own")
            compose.onNodeWithTag(TodosTags.LEAVE).assertDoesNotExist()
            reach(TodosTags.ARCHIVE)
            waitForText("for you and for Korbinian")
            shot("archive")
            compose.onNodeWithText("Cancel").performClick()
            compose
                .onNode(
                    androidx.compose.ui.test
                        .hasContentDescription("Back"),
                ).performClick()

            reach(TodosTags.NEW_LIST)
            waitForTag(TodosTags.PICK_DONE)
            compose.onNodeWithTag(TodosTags.NAME).performTextInput("Buchclub")
            compose.onNodeWithTag(TodosTags.PICK_DONE).performClick()
            reach(TodosTags.ADD_PERSON)
            waitForTag(TodosTags.SHARE)
            compose.onNodeWithTag(TodosTags.SHARE).assertIsNotEnabled()
            // The people arrive after the sheet does.
            waitForText("Korbinian Pfennigsdorf")
            compose.onNodeWithText("Korbinian Pfennigsdorf").performClick()
            compose.onNodeWithTag(TodosTags.SHARE).assertIsEnabled()
            shot("share")
            compose.onNodeWithTag(TodosTags.SHARE).performClick()
            waitForText("Can edit")
            waitForText("is shared with")
            shot("shared")
        }

    @Test
    fun twoTagsBecomeOne() =
        inEveryLook("todos-tags") { shot ->
            settings("tags")
            waitForText("Behördenkram")
            shot("all")
            compose.onNodeWithText("Anrufe").performClick()
            waitForTag(TodosTags.MERGE)
            shot("one")
            compose.onNodeWithTag(TodosTags.COLOUR).performClick()
            waitForText("From its name")
            shot("colours")
            compose.onNodeWithText("From its name", substring = true).performClick()
            compose.waitForIdle()
            reach(TodosTags.MERGE)
            waitForTag(TodosTags.settings("into-Geburtstage"))
            shot("merge")
            reach(TodosTags.settings("into-Geburtstage"))
            waitForText("is now “Geburtstage”")
            compose
                .onNode(hasText("Anrufe") and hasAnyAncestor(hasTestTag(TodosTags.ARRANGE)))
                .assertDoesNotExist()
            shot("merged")
            // The sample server keeps what it is told from one look to the next.
            compose.onNodeWithText("Undo").performClick()
            waitForText("Anrufe")
        }

    @Test
    fun aViewIsPutTogetherWithoutSearchWords() =
        inEveryLook("todos-views") { shot ->
            settings("views")
            waitForText("Logbook")
            shot("all")
            compose.onNodeWithTag(TodosTags.ADD).performClick()
            waitForTag(TodosTags.SAVE)
            compose.onNodeWithTag(TodosTags.SAVE).assertIsNotEnabled()
            compose.onNodeWithTag(TodosTags.NAME).performTextInput("Diese Woche")
            compose.onNodeWithText("Planned for").performScrollTo().performClick()
            waitForText("The next 7 days")
            shot("days")
            compose.onNodeWithText("The next 7 days, and what is late").performClick()
            compose.waitForIdle()
            shot("new")
            compose.onNodeWithTag(TodosTags.SAVE).performClick()
            waitForText("is saved")
            waitForText("Diese Woche")
            shot("saved")
        }

    @Test
    fun theCalendarSection() =
        inEveryLook("todos-calendar", "pai://todos") { shot ->
            tap(TodosTags.MORE)
            waitForText("Todos settings")
            compose.onNodeWithText("Todos settings").performClick()
            reach(TodosTags.CALENDAR)
            waitForText("Syncing")
            shot("link")
            reach(CalendarTags.disconnect(TodosFixtures.LINK))
            waitForText("Leave the events")
            shot("disconnect")
            compose.onNodeWithText("Leave the events in the calendar").performClick()
            androidx.test.espresso.Espresso
                .pressBack()
            compose.waitForIdle()
            compose
                .onNodeWithTag(CalendarTags.SCREEN)
                .performScrollToNode(hasTestTag(CalendarTags.CONNECT))
            compose.onNodeWithTag(CalendarTags.CONNECT).performClick()
            waitForText("An account you already connected")
            shot("connect")
            // An unfinished connection waits for the person, also in the next look.
            androidx.test.espresso.Espresso
                .pressBack()
            waitForText("Syncing")
        }
}
