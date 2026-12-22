package com.frederikberg.pai.todos.calendar

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarOtherConnection
import com.frederikberg.pai.contract.CalendarOverview
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.kit.todos.CalendarState
import com.frederikberg.pai.kit.todos.ConnectForm
import com.frederikberg.pai.kit.todos.ConnectStep
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.todos.TodoRowItem
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class CalendarScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private val overview =
        ContractJson.decodeFromString(
            CalendarOverview.serializer(),
            TodosFixtures.routes.getValue("GET /api/todos/calendar"),
        )

    private fun actions() =
        CalendarActions(
            onBack = {},
            onRetry = { calls += "retry" },
            onConnect = { calls += "connect" },
            onResume = { calls += "resume" },
            onSync = { calls += "sync:${it.id}" },
            onPause = { l, p -> calls += "pause:${l.id}:$p" },
            onDisconnect = { calls += "disconnect:${it.id}" },
            onSettle = { l, apply -> calls += "settle:${l.id}:$apply" },
            onMakeTodo = { _, uid -> calls += "make:$uid" },
            onLoadActivity = {},
            onUndoLine = { _, line -> calls += "undo:${line.id}" },
            onUndoSince = {},
            onNewPassword = {},
            onRemoveAccount = {},
            onDismissFailure = {},
        )

    private fun showSection(state: CalendarState) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                CalendarScreen(
                    state,
                    mapOf(TodosFixtures.PERSONAL to "Personal"),
                    Instant.parse("2026-12-22T08:00:40Z"),
                    actions(),
                )
            }
        }
    }

    @Test
    fun theSectionShowsAConnectedLinkWithItsCountsAndPassesThePressesOn() {
        showSection(CalendarState(overview = overview, loaded = true))
        compose.onNodeWithText("Todos").assertExists()
        compose.onNodeWithText("In step, checked 40 s ago").assertExists()
        // Each number carries its noun.
        compose.onNodeWithText("40 todos in step · 1 held · 2 events left alone").assertExists()
        compose.onNodeWithTag(CalendarTags.sync(TodosFixtures.LINK)).performClick()
        compose.onNodeWithTag(CalendarTags.pause(TodosFixtures.LINK)).performClick()
        compose.onNodeWithTag(CalendarTags.disconnect(TodosFixtures.LINK)).performClick()
        assertEquals(
            listOf(
                "sync:${TodosFixtures.LINK}",
                "pause:${TodosFixtures.LINK}:true",
                "disconnect:${TodosFixtures.LINK}",
            ),
            calls,
        )
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-calendar.png")
    }

    @Test
    fun withoutALinkTheSectionSaysWhatItIsForAndOffersTheConnectButton() {
        showSection(CalendarState(overview = CalendarOverview(), loaded = true))
        compose.onNodeWithTag(CalendarTags.EMPTY).assertExists()
        compose.onNodeWithTag(CalendarTags.CONNECT).performClick()
        assertEquals(listOf("connect"), calls)
    }

    @Test
    fun aFailedFirstReadOffersTheRetry() {
        showSection(
            CalendarState(
                loaded = true,
                failed =
                    com.frederikberg.pai.kit.todos
                        .CalendarFailure(null, "", unreachable = true),
            ),
        )
        compose.onNodeWithTag(CalendarTags.RETRY).performClick()
        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun aLeftAloneEventBecomesATodoOnlyByTheMakeButton() {
        showSection(CalendarState(overview = overview, loaded = true))
        compose.onNodeWithText("Repeating events (2)").performClick()
        compose.onNodeWithTag(CalendarTags.makeTodo("abc-1")).performClick()
        assertEquals(listOf("make:abc-1"), calls)
    }

    private val lists = listOf(TodoList(TodosFixtures.PERSONAL, "Personal", role = "owner"))

    private fun connect(
        form: ConnectForm,
        signIn: (String) -> Unit = {},
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                CalendarConnectScreen(
                    form,
                    lists,
                    suggestedHosts = emptyList(),
                    actions =
                        ConnectActions(
                            onEdit = { change -> calls += "edit:" + change(form).let { "${it.url}|${it.username}" } },
                            onSignIn = signIn,
                            onReloadCalendars = {},
                            onChooseCalendar = { calls += "calendar" },
                            onChooseScope = { calls += "scope" },
                            onRefreshPreview = { calls += "again" },
                            onStart = { calls += "start" },
                            onBack = { calls += "back" },
                            onLeave = { calls += "leave" },
                        ),
                )
            }
        }
    }

    @Test
    fun theSignInButtonWaitsForAllThreeFieldsAndHandsTheTypedPasswordOn() {
        var sent: String? = null
        connect(ConnectForm(url = "cloud.example.com", username = "alex")) { sent = it }
        compose.onNodeWithTag(CalendarTags.SIGN_IN).assertIsNotEnabled()
        compose.onNodeWithTag(CalendarTags.PASSWORD).performTextInput("app-pw-not-real")
        compose.onNodeWithTag(CalendarTags.SIGN_IN).assertIsEnabled().performClick()
        assertEquals("app-pw-not-real", sent)
        // The field draws dots, never the text.
        compose.onNodeWithText("app-pw-not-real").assertDoesNotExist()
    }

    @Test
    fun aRefusedSignInSaysWhatToDoAndKeepsWhatWasTyped() {
        connect(
            ConnectForm(
                url = "cloud.example.com",
                username = "alex",
                failure =
                    com.frederikberg.pai.kit.todos
                        .CalendarFailure("calendar_sign_in", "Sign-in refused."),
            ),
        )
        compose.onNodeWithTag(CalendarTags.ERROR).assertExists()
        compose.onNodeWithText("cloud.example.com").assertExists()
        compose.onNodeWithText("alex").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-calendar-connect.png")
    }

    private val preview = CalendarPreview("pv-1", "k1", creates = 40, timezone = "Europe/Berlin")

    @Test
    fun theReviewStepCannotStartBesideAnotherConnectionUntilThePersonSaysSo() {
        val other = preview.copy(otherConnection = CalendarOtherConnection(count = 3, newest = "2026-12-20"))
        val form =
            ConnectForm(
                step = ConnectStep.Review,
                chosen = "https://c/todos/",
                preview = other,
                calendars = listOf(CalendarInfo("https://c/todos/", "Todos")),
            )
        connect(form)
        compose.onNodeWithTag(CalendarTags.START).assertIsNotEnabled()
        compose.onNodeWithText("Start anyway, beside them. New events then do not become todos.").performClick()
        assertEquals(listOf("edit:|"), calls)
    }

    @Test
    fun theReviewStepStartsWhenNothingStandsInTheWay() {
        connect(ConnectForm(step = ConnectStep.Review, preview = preview))
        compose.onNodeWithText("40 todos will appear in the calendar.").assertExists()
        compose.onNodeWithTag(CalendarTags.START).assertIsEnabled().performClick()
        assertEquals(listOf("start"), calls)
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/todos-calendar-review.png")
    }

    @Test
    fun aRowShowsTheLengthOfATimedTodo() {
        val todo: Todo = ContractJson.decodeFromString(Todo.serializer(), TodosFixtures.TIMED)
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                TodoRowItem(
                    row = TodoRows.rowOf(todo, TodosState()),
                    today = LocalDate.of(2026, 12, 12),
                    canTick = true,
                    onTick = {},
                    onOpen = {},
                )
            }
        }
        compose.onNodeWithText("Today 17:00\u201318:30", substring = true).assertExists()
    }
}
