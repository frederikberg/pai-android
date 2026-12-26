package com.frederikberg.pai.todos.calendar

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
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
import com.frederikberg.pai.contract.CalendarUndoAnswer
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Todo
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.kit.fixtures.TodosFixtures
import com.frederikberg.pai.kit.todos.CalendarDialog
import com.frederikberg.pai.kit.todos.CalendarFailure
import com.frederikberg.pai.kit.todos.CalendarState
import com.frederikberg.pai.kit.todos.ConnectForm
import com.frederikberg.pai.kit.todos.ConnectStep
import com.frederikberg.pai.kit.todos.PreviewStale
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosState
import com.frederikberg.pai.todos.TodoRowItem
import com.frederikberg.pai.todos.TodoRowLook
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
            onNewPassword = { calls += "password:${it.id}" },
            onRemoveAccount = {},
            onDismissFailure = {},
        )

    private fun showSection(state: CalendarState) {
        compose.setContent {
            PaiTheme {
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
        compose.onNodeWithText("Calendar “Aufgaben”").assertExists()
        compose.onNodeWithText("Syncing").assertExists()
        compose.onNodeWithText("In sync. 40 todos are in your calendar, checked 40\u00A0s ago.").assertExists()
        compose.onNodeWithText("1 todo could not be synced").assertExists()
        compose.onNodeWithText("3 done todos kept").assertDoesNotExist()
        compose.onNodeWithTag(CalendarTags.sync(TodosFixtures.LINK)).performClick()
        compose.onNodeWithTag(CalendarTags.pause(TodosFixtures.LINK)).performClick()
        compose.onNodeWithTag(CalendarTags.disconnect(TodosFixtures.LINK)).performScrollTo().performClick()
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
        compose.onNodeWithText("Details").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "In the calendar before syncing started (1)",
                substring = true,
            ).performScrollTo()
            .performClick()
        compose.onNodeWithTag(CalendarTags.makeTodo("abc-3")).performClick()
        assertEquals(listOf("make:abc-3"), calls)
    }

    @Test
    fun anEventTheServerSaysCannotBecomeATodoOffersNoButtonAndAnUntitledOneSaysSo() {
        showSection(CalendarState(overview = overview, loaded = true))
        compose.onNodeWithText("Details").performScrollTo().performClick()
        compose.onNodeWithText("Repeating events (2)", substring = true).performScrollTo().performClick()
        compose.onNodeWithText("Chorprobe").assertExists()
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
        compose.onNodeWithText("Details").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "In the calendar before syncing started (1)",
                substring = true,
            ).performScrollTo()
            .performClick()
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
        compose.onNodeWithText("waltraud at cloud.example.com", substring = true).assertExists()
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
            PaiTheme {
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
    fun theFirstStepOffersTheAccountsAlreadyConnectedAndTheProvidersByName() {
        connect(ConnectForm(), around = overview)
        compose.onNodeWithText("An account you already connected").assertExists()
        compose.onNodeWithTag(CalendarTags.account(overview.accounts.single().id)).performClick()
        assertEquals(listOf("use:${overview.accounts.single().id}"), calls)
        compose.onNodeWithTag(CalendarTags.provider("ICloud")).assertExists()
        compose.onNodeWithTag(CalendarTags.provider("Fastmail")).assertExists()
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
        // A password form has no user name to check.
        compose.onNodeWithText("user name", substring = true).assertDoesNotExist()
        compose.onNodeWithTag(CalendarTags.NEW_PASSWORD).performTextInput("fresh-not-real")
        compose.onNodeWithTag(CalendarTags.PASSWORD_SAVE).performClick()
        assertEquals(listOf("renew:fresh-not-real"), calls)
    }

    @Test
    fun aTagTheListDoesNotHaveIsRefusedInTheFieldAndOnlyThisListsTagsAreOffered() {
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
            PaiTheme {
                TodoRowItem(
                    row = TodoRows.rowOf(todo, TodosState()),
                    look =
                        TodoRowLook(
                            LocalDate.of(2026, 12, 12),
                            java.time.LocalTime.NOON,
                            com.frederikberg.pai.kit.todos
                                .TagColors(emptyList()),
                        ),
                    canTick = true,
                    onTick = {},
                    onOpen = {},
                )
            }
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        compose.onNodeWithText(TodoWords.time(context, "17:00", 90), substring = true).assertExists()
    }

    private val stalledSince = "2026-12-22T01:00:00+00:00"

    private fun stalled(error: String?) =
        overview.copy(links = overview.links.map { it.copy(stalledSince = stalledSince, lastError = error) })

    @Test
    fun aStalledLinkSaysItStoppedSyncingWithTheNextStepAndTheBadge() {
        showSection(CalendarState(overview = stalled("The calendar server answered (HTTP 503)."), loaded = true))
        compose.onNodeWithTag(CalendarTags.STALLED).assertExists()
        compose.onNodeWithText("This calendar has stopped syncing").assertExists()
        compose.onNodeWithText("Not syncing").assertExists()
        compose
            .onNodeWithText(
                "Every try since then failed; the last one said: The calendar server answered (HTTP 503). " +
                    "The sync tries again every hour by itself, and nothing is lost meanwhile. " +
                    "Check that your calendar server is up, then press Sync now.",
            ).assertExists()
        compose.onNodeWithText("In sync", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Last successful check 40\u00A0s ago").assertExists()
    }

    @Test
    fun aStalledLinkWithoutAnErrorSaysTheSyncItselfIsNotRunning() {
        showSection(CalendarState(overview = stalled(null), loaded = true))
        compose.onNodeWithText("No sync has finished for hours, and none failed", substring = true).assertExists()
    }

    @Test
    fun aLinkWithWritesWaitingDoesNotClaimToBeUpToDate() {
        val waiting =
            overview.copy(
                links = overview.links.map { it.copy(counts = it.counts.copy(waiting = 7)) },
            )
        showSection(CalendarState(overview = waiting, loaded = true))
        compose.onNodeWithText("In sync", substring = true).assertDoesNotExist()
        compose.onNodeWithText("7 changes are waiting for the calendar, checked 40\u00A0s ago").assertExists()
    }

    @Test
    fun aFailedCheckOffersTheNewPasswordOnTheCardAndSaysItTriesAgain() {
        val failed =
            overview.copy(
                links =
                    overview.links.map {
                        it.copy(lastError = "The server answered 503.", lastPassAt = "2026-12-22T08:00:30.000000+00:00")
                    },
            )
        showSection(CalendarState(overview = failed, loaded = true))
        compose.onNodeWithText("(the sync tries again by itself)", substring = true).assertExists()
        compose.onNodeWithTag(CalendarTags.CARD_PASSWORD).performClick()
        assertEquals(listOf("password:${overview.accounts.single().id}"), calls)
    }

    @Test
    fun theActivityShowsWhenEachChangeHappenedAndPutsWhatCanBeTakenBackFirst() {
        val activity =
            listOf(
                CalendarActivityLine("w1", at = "2025-12-22T08:00:00+00:00", text = "Wrote 2 events to the calendar"),
                CalendarActivityLine(
                    "c1",
                    at = "2025-12-22T07:00:00+00:00",
                    text = "Moved a todo",
                    changeId = "x",
                    seqBefore = 1,
                ),
            )
        showSection(CalendarState(overview = overview, loaded = true, activity = mapOf(TodosFixtures.LINK to activity)))
        compose.onNodeWithText("Recent changes", substring = true).performClick()
        compose.onNodeWithText("Dec 22, 2025 9:00 AM").assertExists()
        val moved =
            compose
                .onNodeWithText("Moved a todo")
                .fetchSemanticsNode()
                .boundsInRoot.top
        val wrote =
            compose
                .onNodeWithText("Wrote 2 events to the calendar")
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue("a change with Undo comes before a calendar write", moved < wrote)
    }

    @Test
    fun aMixedStoppedPlanCountsItsKindsAndLeavesTheLeftAloneEventsBelowTheButtons() {
        val effects =
            List(6) { CalendarEffect("unschedule", "t$it", title = "Todo $it") } + CalendarEffect("skip", "t9")
        val plan =
            CalendarPreview(
                "stopped-1",
                "k1",
                effects = effects,
                effectsTotal = 7,
                leftAlone = listOf(CalendarLeftAloneGroup("guests", 1, listOf(CalendarLeftAloneItem("g1", "Lunch")))),
            )
        val held =
            overview.links.single().copy(
                state = CalendarLinkState.Held,
                hold = CalendarHold("guard", "7 events of todos disappeared at once.", preview = plan),
            )
        showSection(CalendarState(overview = overview.copy(links = listOf(held)), loaded = true))
        compose.onNodeWithText("Applying it: 6 lose their day, 1 skips a day.").assertExists()
        compose.onNodeWithText("Change 7 todos as the calendar says").assertExists()
        val apply =
            compose
                .onNodeWithTag(CalendarTags.apply(TodosFixtures.LINK))
                .fetchSemanticsNode()
                .boundsInRoot.top
        val left =
            compose
                .onNodeWithText("Left alone")
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue("the left-alone groups come after the buttons", apply < left)
        compose.onNodeWithText("Will lose its day", substring = true).assertDoesNotExist()
    }

    private fun undoSince(
        lines: Int,
        picked: Int? = null,
    ): CalendarDialog.UndoSince {
        val all =
            List(lines) {
                CalendarActivityLine(
                    "u$it",
                    at = "2025-12-22T08:00:00+00:00",
                    text = "Took the day off todo T-$it",
                    changeId = "c$it",
                    seqBefore = it.toLong(),
                    undone = it == 1,
                )
            }
        return CalendarDialog.UndoSince(
            overview.links.single(),
            all,
            from = picked?.let { all[it] },
            counts = picked?.let { CalendarUndoAnswer(changes = 7, todos = 7, removesTodos = 1) },
        )
    }

    private fun showUndoSince(dialog: CalendarDialog.UndoSince) {
        compose.setContent {
            PaiTheme {
                UndoSinceDialog(
                    dialog,
                    zone = java.time.ZoneId.of("Europe/Berlin"),
                    onPick = { calls += "pick:${it.id}" },
                    onConfirm = { calls += "confirm" },
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun undoSinceListsEveryChangeScrollsAndKeepsTheCountSentenceInView() {
        showUndoSince(undoSince(lines = 30, picked = 0))
        compose.onNodeWithTag(CalendarTags.UNDO_SINCE_COUNTS).assertIsDisplayed()
        compose
            .onNodeWithText(
                "This takes back 7 changes in 7 todos. 1 todo the calendar made is removed.",
            ).assertExists()
        // The thirtieth change is reachable by scrolling the list, not cut off; the count stays where it was.
        compose
            .onNodeWithText("Took the day off todo T-29")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        compose.onNodeWithTag(CalendarTags.UNDO_SINCE_COUNTS).assertIsDisplayed()
        compose.onNodeWithText("Undo 7 changes").assertIsDisplayed()
        assertEquals(listOf("pick:u29"), calls)
        compose.onNodeWithText("Dec 22, 2025 9:00 AM · Undone").assertExists()
    }

    @Test
    fun removingAnAccountAsksFirstAndSaysItsPasswordIsForgotten() {
        val account = overview.accounts.single()
        compose.setContent {
            PaiTheme {
                RemoveAccountDialog(account, onConfirm = { calls += "confirm" }, onDismiss = { calls += "dismiss" })
            }
        }
        compose.onNodeWithText("Remove waltraud at cloud.example.com?").assertExists()
        compose.onNodeWithText("Its password is forgotten.", substring = true).assertExists()
        compose.onNodeWithTag(CalendarTags.REMOVE_CONFIRM).performClick()
        assertEquals(listOf("confirm"), calls)
    }

    @Test
    fun disconnectingNamesTheCalendarSoOnesCalledTodosReadRight() {
        val link = overview.links.single()
        compose.setContent {
            PaiTheme {
                DisconnectDialog(CalendarDialog.Disconnect(link, events = 2), onConfirm = {}, onDismiss = {})
            }
        }
        compose.onNodeWithText("Disconnect the calendar “Aufgaben”?").assertExists()
    }

    @Test
    fun anEmptySignInFormLeavesAtOnce() {
        connect(ConnectForm())
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("leave"), calls)
    }

    @Test
    fun leavingTheSignInWithSomethingTypedAsksFirstAndKeepingTypingStays() {
        connect(ConnectForm(url = "cloud.example.com"))
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Leave without signing in?").assertExists()
        assertEquals(emptyList<String>(), calls)
        compose.onNodeWithText("Keep typing").performClick()
        compose.onNodeWithText("Leave without signing in?").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithTag(CalendarTags.LEAVE_CONFIRM).performClick()
        assertEquals(listOf("leave"), calls)
    }

    @Test
    fun theAppPasswordCanBeShownWhileItIsTyped() {
        connect(ConnectForm(url = "cloud.example.com", username = "alex"))
        compose.onNodeWithTag(CalendarTags.PASSWORD).performTextInput("typo-not-real")
        compose.onNodeWithTag(CalendarTags.PASSWORD).assert(HIDDEN)
        compose.onNodeWithTag(CalendarTags.PASSWORD_TOGGLE).performClick()
        compose.onNodeWithTag(CalendarTags.PASSWORD).assert(HIDDEN.not()).assertTextContains("typo-not-real")
        compose.onNodeWithText("Hide").assertExists()
    }

    @Test
    fun theReviewNamesTheCalendarTheListAndTheTagBeforeAnythingIsStarted() {
        connect(
            ConnectForm(
                step = ConnectStep.Review,
                chosen = "https://c/todos/",
                listId = TodosFixtures.PERSONAL,
                tag = "#Errands",
                calendars = listOf(CalendarInfo("https://c/todos/", "Todos")),
                preview = preview,
            ),
        )
        compose.onNodeWithText("Calendar “Todos”, with the todos of the list Personal tagged #Errands.").assertExists()
    }

    @Test
    fun aLongListOfTodosThatWillBeMadeArrivesFoldedSoTheChoiceStaysOnScreen() {
        val effects = List(14) { CalendarEffect("import", "t$it", title = "Event $it") }
        connect(
            ConnectForm(
                step = ConnectStep.Review,
                preview = preview.copy(effects = effects, effectsTotal = 14),
                offered = 14,
                existing = "from_today",
            ),
        )
        compose.onNodeWithText("Todos that will change (14)", substring = true).assertExists()
        compose.onNodeWithText("Will become a todo: Event 0").assertDoesNotExist()
        compose.onNodeWithTag(CalendarTags.EXISTING_FROM_TODAY).assertExists()
    }

    @Test
    fun beforeStartingTheLeftAloneEventsAreNotToldInThePastTense() {
        val group =
            CalendarLeftAloneGroup("existing_at_start", 1, listOf(CalendarLeftAloneItem("e1", "Dentist", "2026-12-24")))
        connect(ConnectForm(step = ConnectStep.Review, preview = preview.copy(leftAlone = listOf(group))))
        compose.onNodeWithText("Details").performScrollTo().performClick()
        compose
            .onNodeWithText(
                "In the calendar before syncing started (1)",
                substring = true,
            ).performScrollTo()
            .performClick()
        compose
            .onNodeWithText(
                "These events are in the calendar already and are not made into todos.",
                substring = true,
            ).assertExists()
        compose.onNodeWithText("they were not made", substring = true).assertDoesNotExist()
    }

    @Test
    fun aCalendarMadeAMomentAgoIsNotToldItsEmptyEventsAreLeftAlone() {
        val made = CalendarInfo("https://c/todos/", "Todos", items = 0)
        connect(
            ConnectForm(
                step = ConnectStep.Review,
                chosen = made.url,
                created = made,
                calendars = listOf(made),
                preview = preview,
            ),
        )
        compose.onNodeWithText("Events already in the calendar are left alone.").assertDoesNotExist()
    }

    @Test
    fun aWordTheListHasNoTagForStillOffersTheListsTags() {
        val tags = listOf(TodoTag("t1", TodosFixtures.PERSONAL, "Errands"))
        connect(ConnectForm(step = ConnectStep.Scope, listId = TodosFixtures.PERSONAL, tag = "chores"), tags = tags)
        compose.onNodeWithTag(CalendarTags.tag("Errands")).assertExists()
    }

    @Test
    fun reconnectingOffersFirstTheCalendarThatHoldsTheTodosEventsAndKeepsThePersonsOwnPick() {
        val old = CalendarInfo("https://c/todos/", "Todos", items = 4, todoEvents = 3)
        val form =
            ConnectForm(
                step = ConnectStep.Calendar,
                account = overview.accounts.single(),
                chosen = old.url,
                calendars = listOf(old, CalendarInfo("https://c/personal/", "Personal", items = 2)),
            )
        connect(form)
        compose
            .onNodeWithText(
                "Holds 3 events of your todos from an earlier connection.",
                substring = true,
            ).assertExists()
        compose.onNodeWithText("Recommended.", substring = true).assertExists()
        compose.onNodeWithText("The calendar “Todos” already holds 4 items").assertExists()
        compose
            .onNodeWithText(
                "Events of your todos are paired with their todos again",
                substring = true,
            ).assertExists()
    }

    @Test
    fun aCalendarHoldingOnlyTheTodosEventsHasNoAlreadyHoldsWarning() {
        val old = CalendarInfo("https://c/todos/", "Todos", items = 3, todoEvents = 3)
        connect(
            ConnectForm(
                step = ConnectStep.Calendar,
                account = overview.accounts.single(),
                chosen = old.url,
                calendars = listOf(old),
            ),
        )
        compose.onNodeWithText("already holds", substring = true).assertDoesNotExist()
    }

    private companion object {
        /** A field that draws dots for its letters. */
        val HIDDEN = SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)
    }
}
