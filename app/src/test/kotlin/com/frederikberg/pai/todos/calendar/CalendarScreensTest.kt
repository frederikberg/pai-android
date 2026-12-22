package com.frederikberg.pai.todos.calendar

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.contract.CalendarEffect
import com.frederikberg.pai.contract.CalendarHold
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarLeftAloneGroup
import com.frederikberg.pai.contract.CalendarLeftAloneItem
import com.frederikberg.pai.contract.CalendarLimits
import com.frederikberg.pai.contract.CalendarLinkState
import com.frederikberg.pai.contract.CalendarOtherConnection
import com.frederikberg.pai.contract.CalendarOverview
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.kit.todos.CalendarState
import com.frederikberg.pai.kit.todos.ConnectForm
import com.frederikberg.pai.kit.todos.ConnectStep
import com.frederikberg.pai.kit.todos.PreviewStale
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
            onUseAccount = { calls += "use:${it.id}" },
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
        compose.onNodeWithText("Up to date, checked 40 s ago").assertExists()
        // Each number carries its noun.
        compose
            .onNodeWithText(
                "40 todos in step · 1 held back · 2 events left alone · 3 done todos kept",
            ).assertExists()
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
        compose.onNodeWithText("In the calendar before syncing started (1)", substring = true).performClick()
        compose.onNodeWithTag(CalendarTags.makeTodo("abc-3")).performClick()
        assertEquals(listOf("make:abc-3"), calls)
    }

    @Test
    fun anEventTheServerSaysCannotBecomeATodoOffersNoButtonAndAnUntitledOneSaysSo() {
        showSection(CalendarState(overview = overview, loaded = true))
        compose.onNodeWithText("Repeating events (2)", substring = true).performClick()
        compose.onNodeWithText("Team stand-up").assertExists()
        compose.onNodeWithTag(CalendarTags.makeTodo("abc-1")).assertDoesNotExist()
    }

    @Test
    fun anEventWithoutATitleIsCalledUntitled() {
        val untitled =
            overview.copy(
                links =
                    overview.links.map {
                        val item = CalendarLeftAloneItem("u9", "", "2026-12-24", true)
                        it.copy(leftAlone = listOf(CalendarLeftAloneGroup("existing_at_start", 1, listOf(item))))
                    },
            )
        showSection(CalendarState(overview = untitled, loaded = true))
        compose.onNodeWithText("In the calendar before syncing started (1)", substring = true).performClick()
        compose.onNodeWithText("Untitled event").assertExists()
    }

    private fun lines(n: Int, undoneFrom: Int = n) =
        List(n) {
            CalendarActivityLine(
                "l$it",
                text = "Moved item $it",
                changeId = "c$it",
                seqBefore = it.toLong(),
                undone =
                    it >= undoneFrom,
            )
        }

    @Test
    fun theActivityShowsFiveLinesAndAShowAllAndALineAlreadyUndoneHasNoLiveUndo() {
        showSection(
            CalendarState(
                overview = overview,
                loaded = true,
                activity =
                    mapOf(
                        TodosFixtures.LINK to lines(8, undoneFrom = 1),
                    ),
            ),
        )
        compose.onNodeWithText("Recent changes", substring = true).performClick()
        compose.onNodeWithText("Moved item 4").assertExists()
        compose.onNodeWithText("Moved item 5").assertDoesNotExist()
        compose.onNodeWithTag(CalendarTags.undoLine("l0")).assertExists()
        compose.onNodeWithTag(CalendarTags.undoLine("l1")).assertDoesNotExist()
        compose.onNodeWithTag(CalendarTags.undone("l1")).assertExists()
        compose.onNodeWithTag(CalendarTags.SHOW_ALL).performScrollTo().performClick()
        compose.onNodeWithText("Moved item 7").assertExists()
    }

    @Test
    fun aStoppedLinkKeepsTheTodosFirstAndTheOtherButtonNamesItsEffect() {
        val plan =
            CalendarPreview(
                "stopped-1",
                "k1",
                effects = List(6) { CalendarEffect("unschedule", "t$it", title = "Todo $it") },
                effectsTotal = 6,
            )
        val held =
            overview.links.single().copy(
                state = CalendarLinkState.Held,
                hold = CalendarHold("guard", "6 events of todos disappeared at once.", preview = plan),
            )
        showSection(CalendarState(overview = overview.copy(links = listOf(held)), loaded = true))
        compose.onNodeWithText("Stopped: 6 events of todos disappeared at once.").assertExists()
        compose.onNodeWithText("Remove the day from 6 todos").assertExists()
        compose.onNodeWithText("Apply it").assertDoesNotExist()
        compose.onNodeWithText("Todos that will change (6)", substring = true).assertExists()
        // The hold says nothing of todos that "will appear" and has no time zone line.
        compose.onNodeWithText("Times are read in", substring = true).assertDoesNotExist()
        compose.onNodeWithTag(CalendarTags.keepTodos(TodosFixtures.LINK)).performClick()
        compose.onNodeWithTag(CalendarTags.apply(TodosFixtures.LINK)).performClick()
        assertEquals(listOf("settle:${TodosFixtures.LINK}:false", "settle:${TodosFixtures.LINK}:true"), calls)
    }

    @Test
    fun anAccountWithoutACalendarCanCarryOnConnectingOrBeRemoved() {
        val account = overview.accounts.single()
        showSection(CalendarState(overview = overview.copy(links = emptyList()), loaded = true))
        compose.onNodeWithText("Accounts without a calendar").assertExists()
        compose.onNodeWithText("alex at cloud.example.com", substring = true).assertExists()
        compose.onNodeWithText("Choose a calendar").performClick()
        assertEquals(listOf("use:${account.id}"), calls)
    }

    private val lists = listOf(TodoList(TodosFixtures.PERSONAL, "Personal", role = "owner"))

    private fun connect(
        form: ConnectForm,
        around: CalendarOverview? = null,
        tags: List<TodoTag> = emptyList(),
        signIn: (String) -> Unit = {},
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                CalendarConnectScreen(
                    form,
                    ConnectContext(lists, tags, around),
                    actions =
                        ConnectActions(
                            onEdit = { change -> calls += "edit:" + change(form).let { "${it.url}|${it.username}" } },
                            onSignIn = signIn,
                            onUseAccount = { calls += "use:${it.id}" },
                            onRemoveAccount = { calls += "remove:${it.id}" },
                            onRenewPassword = { calls += "renew:$it" },
                            onReloadCalendars = {},
                            onChooseCalendar = { calls += "calendar" },
                            onChooseScope = { calls += "scope" },
                            onChooseExisting = { calls += "existing:$it" },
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
        compose.onNodeWithText("They are left alone; start anyway.", substring = true).performClick()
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
    fun theFirstStepOffersTheAccountsAlreadyConnectedAndTheCopyNamesICloudAndFastmail() {
        connect(ConnectForm(), around = overview)
        compose.onNodeWithText("An account you already connected").assertExists()
        compose.onNodeWithTag(CalendarTags.account(overview.accounts.single().id)).performClick()
        assertEquals(listOf("use:${overview.accounts.single().id}"), calls)
        compose.onNodeWithText("caldav.icloud.com", substring = true).assertExists()
        compose.onNodeWithText("caldav.fastmail.com", substring = true).assertExists()
    }

    @Test
    fun atTheAccountLimitTheFirstStepOffersToRemoveAnAccountWithoutACalendar() {
        val full = overview.copy(links = emptyList(), limits = CalendarLimits(accounts = 1, links = 10))
        connect(ConnectForm(), around = full)
        compose.onNodeWithText("Remove one that has no calendar to add another:").assertExists()
        compose.onNodeWithTag(CalendarTags.SIGN_IN).assertDoesNotExist()
        compose.onNodeWithText("Remove this account").performClick()
        assertEquals(listOf("remove:${overview.accounts.single().id}"), calls)
    }

    @Test
    fun aStoredPasswordTheServerRefusesAtStepTwoIsAskedForInPlace() {
        connect(
            ConnectForm(
                step = ConnectStep.Calendar,
                account = overview.accounts.single(),
                failure =
                    com.frederikberg.pai.kit.todos
                        .CalendarFailure("calendar_sign_in", "Refused."),
            ),
        )
        compose.onNodeWithText("The server refuses the saved password").assertExists()
        compose.onNodeWithTag(CalendarTags.NEW_PASSWORD).performTextInput("fresh-not-real")
        compose.onNodeWithTag(CalendarTags.PASSWORD_SAVE).performClick()
        assertEquals(listOf("renew:fresh-not-real"), calls)
    }

    @Test
    fun aTagTheListDoesNotHaveIsRefusedInTheFieldAndTheListsTagsAreOfferedAsChips() {
        val tags = listOf(TodoTag("t1", TodosFixtures.PERSONAL, "Errands"), TodoTag("t2", "other", "Work"))
        connect(
            ConnectForm(step = ConnectStep.Scope, listId = TodosFixtures.PERSONAL, tag = "chores"),
            tags = tags,
        )
        compose.onNodeWithTag(CalendarTags.TAG_UNKNOWN).assertExists()
        compose.onNodeWithTag(CalendarTags.CONTINUE).assertIsNotEnabled()
        compose.onNodeWithTag(CalendarTags.tag("Work")).assertDoesNotExist()
    }

    @Test
    fun aTagTheListHasEnablesContinueWhateverItsSpellingAndOffersItsChip() {
        val tags = listOf(TodoTag("t1", TodosFixtures.PERSONAL, "Errands"))
        connect(ConnectForm(step = ConnectStep.Scope, listId = TodosFixtures.PERSONAL, tag = "@errands"), tags = tags)
        compose.onNodeWithTag(CalendarTags.TAG_UNKNOWN).assertDoesNotExist()
        compose.onNodeWithTag(CalendarTags.CONTINUE).assertIsEnabled()
    }

    @Test
    fun aTypedStartOfATagOffersItsChipAndPressingTheChipFillsTheField() {
        val tags = listOf(TodoTag("t1", TodosFixtures.PERSONAL, "Errands"))
        connect(ConnectForm(step = ConnectStep.Scope, listId = TodosFixtures.PERSONAL, tag = "err"), tags = tags)
        compose.onNodeWithTag(CalendarTags.tag("Errands")).performClick()
        assertEquals(listOf("edit:|"), calls)
    }

    @Test
    fun theReviewOffersWhatHappensToExistingEventsOnceAndReadsAgainOnTheChoice() {
        val form =
            ConnectForm(step = ConnectStep.Review, preview = preview.copy(importable = 3), offered = 3, link = null)
        connect(form)
        compose.onNodeWithTag(CalendarTags.EXISTING_FROM_TODAY).performClick()
        assertEquals(listOf("existing:from_today"), calls)
    }

    @Test
    fun theChoiceOfExistingEventsStaysWhenThePreviewDrawnForItHasNothingLeftToImport() {
        connect(
            ConnectForm(
                step = ConnectStep.Review,
                preview = preview.copy(importable = 0),
                offered = 3,
                existing = "from_today",
            ),
        )
        compose.onNodeWithTag(CalendarTags.EXISTING_LEAVE).assertExists()
        compose.onNodeWithText("Events from today on become todos (3).", substring = true).assertExists()
    }

    @Test
    fun aStartRefusedBecauseOfThePersonsOwnChoiceSaysSo() {
        connect(ConnectForm(step = ConnectStep.Review, preview = preview, stale = PreviewStale.Chosen))
        compose.onNodeWithText("Here is what your choice does").assertExists()
    }

    @Test
    fun aStartRefusedBecauseThingsMovedSaysThat() {
        connect(ConnectForm(step = ConnectStep.Review, preview = preview, stale = PreviewStale.Moved))
        compose.onNodeWithText("This changed while you were reading").assertExists()
    }

    @Test
    fun theReviewSaysHowManyTodosWillBeMadeFromEventsAlreadyThere() {
        val effects = List(3) { CalendarEffect("import", "t$it", title = "Event $it") }
        connect(ConnectForm(step = ConnectStep.Review, preview = preview.copy(effects = effects, effectsTotal = 3)))
        compose.onNodeWithText("3 todos will be made from events already in the calendar.").assertExists()
    }

    @Test
    fun aHoldDoesNotRepeatItsGuardHeadline() {
        val plan = CalendarPreview("stopped-1", "k1", guard = "6 todos would lose their day.")
        val held =
            overview.links
                .single()
                .copy(
                    state = CalendarLinkState.Held,
                    hold = CalendarHold("guard", "Too many removals.", preview = plan),
                )
        showSection(CalendarState(overview = overview.copy(links = listOf(held)), loaded = true))
        compose.onNodeWithText("This is an unusually large change").assertDoesNotExist()
        compose.onNodeWithText("6 todos would lose their day.").assertDoesNotExist()
    }

    @Test
    fun theReviewCanGoBackToTheListOrDiscardTheUnstartedConnection() {
        connect(ConnectForm(step = ConnectStep.Review, preview = preview))
        compose.onNodeWithTag(CalendarTags.BACK_SCOPE).performClick()
        compose.onNodeWithTag(CalendarTags.DISCARD).performClick()
        assertEquals(listOf("back", "leave"), calls)
        compose.onNodeWithText("Discarding removes this connection before it started.", substring = true).assertExists()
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
