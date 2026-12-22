package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarAccountCreate
import com.frederikberg.pai.contract.CalendarAccountUpdate
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.contract.CalendarDisconnectAnswer
import com.frederikberg.pai.contract.CalendarEffect
import com.frederikberg.pai.contract.CalendarHold
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarLeftAloneGroup
import com.frederikberg.pai.contract.CalendarLeftAloneItem
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarLinkCreate
import com.frederikberg.pai.contract.CalendarLinkState
import com.frederikberg.pai.contract.CalendarLinkUpdate
import com.frederikberg.pai.contract.CalendarOverview
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.CalendarResolveRequest
import com.frederikberg.pai.contract.CalendarStartRequest
import com.frederikberg.pai.contract.CalendarSyncAnswer
import com.frederikberg.pai.contract.CalendarUndoAnswer
import com.frederikberg.pai.contract.CalendarUndoRequest
import com.frederikberg.pai.contract.TodoApplyResult
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class CalendarStoreTest {
    private val account = CalendarAccount("a1", "Example", "https://cloud.example.com", "alex")
    private val todosCalendar = CalendarInfo("https://c/todos/", "Todos", items = 0)
    private val personal = CalendarInfo("https://c/personal/", "Personal", items = 123, sharedWith = 2)

    private fun link(
        state: CalendarLinkState = CalendarLinkState.Active,
        hold: CalendarHold? = null,
    ) = CalendarLink("k1", "a1", "https://c/todos/", "Todos", listId = "l1", state = state, hold = hold)

    private class Fake(
        var overview: CalendarOverview,
        var calendars: List<CalendarInfo> = emptyList(),
    ) : CalendarRemote {
        val calls = mutableListOf<String>()
        val connects = mutableListOf<CalendarAccountCreate>()
        val starts = mutableListOf<CalendarStartRequest>()
        val resolves = mutableListOf<CalendarResolveRequest>()
        val undos = mutableListOf<CalendarUndoRequest>()
        val disconnects = mutableListOf<Triple<String, Boolean, Boolean>>()
        var failConnect: ApiError? = null
        var failOverview: ApiError? = null
        var failStart: ApiError? = null
        var failSync: ApiError? = null
        var previews = 0
        val previewCalls = mutableListOf<Pair<String?, List<String>?>>()
        var failResolve: ApiError? = null
        var previewOverride: CalendarPreview? = null
        var resolveLink: CalendarLink? = null
        var failUpdateAccount: ApiError? = null
        val accountUpdates = mutableListOf<String>()
        var created = mutableListOf<CalendarLinkCreate>()
        var previewId = "pv-1"
        var linkCreates = 0
        var calendarCreates = 0
        var syncStatus = "ran"
        var removable = 40
        var lines = listOf<CalendarActivityLine>()
        var undone = mutableListOf<Pair<String, String>>()

        override suspend fun overview(): CalendarOverview {
            failOverview?.let { throw it }
            return overview
        }

        override suspend fun connect(request: CalendarAccountCreate): CalendarAccount {
            connects += request
            failConnect?.let { throw it }
            return CalendarAccount("a1", "Example", "https://cloud.example.com", request.username)
        }

        override suspend fun updateAccount(
            id: String,
            request: CalendarAccountUpdate,
        ): CalendarAccount {
            accountUpdates += id
            failUpdateAccount?.let { throw it }
            return CalendarAccount(id)
        }

        override suspend fun deleteAccount(id: String) = CalendarAccount(id)

        override suspend fun calendars(accountId: String) = calendars

        override suspend fun createCalendar(
            accountId: String,
            name: String,
        ): CalendarInfo {
            calendarCreates++
            return CalendarInfo("https://c/${name.lowercase()}/", name, items = 0)
        }

        override suspend fun createLink(request: CalendarLinkCreate): CalendarLink {
            linkCreates++
            created += request
            return CalendarLink(
                "k1",
                request.accountId,
                request.calendarUrl,
                "Todos",
                listId = request.list,
                state = CalendarLinkState.Preview,
            )
        }

        override suspend fun updateLink(
            id: String,
            request: CalendarLinkUpdate,
        ) = CalendarLink(id, "a1")

        override suspend fun disconnect(
            id: String,
            removeEvents: Boolean,
            dryRun: Boolean,
        ): CalendarDisconnectAnswer {
            disconnects += Triple(id, removeEvents, dryRun)
            return CalendarDisconnectAnswer(removed = !dryRun, events = removable)
        }

        override suspend fun preview(
            linkId: String,
            existing: String?,
            pairs: List<String>?,
        ): CalendarPreview {
            previews++
            previewCalls += existing to pairs
            return previewOverride ?: CalendarPreview(previewId, linkId, creates = 40)
        }

        override suspend fun start(
            linkId: String,
            request: CalendarStartRequest,
        ): CalendarSyncAnswer {
            starts += request
            failStart?.let { throw it }
            return CalendarSyncAnswer(syncStatus, CalendarLink(linkId, "a1"))
        }

        override suspend fun resolve(
            linkId: String,
            request: CalendarResolveRequest,
        ): CalendarSyncAnswer {
            resolves += request
            failResolve?.let { throw it }
            return CalendarSyncAnswer("ran", resolveLink ?: CalendarLink(linkId, "a1"))
        }

        override suspend fun sync(linkId: String): CalendarSyncAnswer {
            calls += "sync"
            failSync?.let { throw it }
            return CalendarSyncAnswer(syncStatus, CalendarLink(linkId, "a1"))
        }

        override suspend fun activity(linkId: String) = lines

        override suspend fun undoSince(
            linkId: String,
            request: CalendarUndoRequest,
        ): CalendarUndoAnswer {
            undos += request
            return CalendarUndoAnswer(changes = 3, todos = 2, removesTodos = 1)
        }

        override suspend fun undoChange(
            changeId: String,
            undoId: String,
        ): TodoApplyResult {
            undone += changeId to undoId
            return TodoApplyResult(applied = 1)
        }
    }

    private fun store(fake: Fake) = CalendarStore(fake, newId = { "new-id" })

    private fun overviewOf(vararg links: CalendarLink) =
        CalendarOverview(
            accounts = listOf(account),
            links = links.toList(),
        )

    private suspend fun CalendarStore.signedIn(fake: Fake): Boolean {
        fake.calendars = listOf(todosCalendar, personal)
        openConnect("l1")
        edit { it.copy(url = "cloud.example.com", username = "alex") }
        return connectAccount("pw-not-real")
    }

    @Test
    fun aFailedFirstReadIsShownWithRetryAndALaterReadRecovers() =
        runTest {
            val fake = Fake(overviewOf(link()))
            fake.failOverview = ApiError.Transport("offline")
            val store = store(fake)
            store.load()
            assertTrue(
                store.state.value.failed
                    ?.unreachable == true,
            )
            assertNull(store.state.value.overview)
            fake.failOverview = null
            store.load()
            assertNull(store.state.value.failed)
            assertEquals(
                1,
                store.state.value.overview
                    ?.links
                    ?.size,
            )
        }

    @Test
    fun aFailedReadKeepsWhatWasShown() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.load()
            fake.failOverview = ApiError.Transport("offline")
            store.load()
            assertEquals(
                1,
                store.state.value.overview
                    ?.links
                    ?.size,
            )
            assertNull(store.state.value.failed)
        }

    @Test
    fun signingInMovesOnWithoutKeepingThePassword() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            assertTrue(store.signedIn(fake))
            val form = store.state.value.connect!!
            assertEquals(ConnectStep.Calendar, form.step)
            assertEquals(2, form.calendars.size)
            assertEquals("pw-not-real", fake.connects.single().password)
            // Nothing the store holds, in any form, carries the password.
            assertFalse(
                store.state.value
                    .toString()
                    .contains("pw-not-real"),
            )
        }

    @Test
    fun aRefusedSignInStaysOnTheFirstStepWithTheServersReason() =
        runTest {
            val fake = Fake(overviewOf())
            fake.failConnect = ApiError.Detail("Sign-in refused.", 400, "calendar_sign_in")
            val store = store(fake)
            store.openConnect("l1")
            edit(store, "cloud.example.com", "alex")
            assertFalse(store.connectAccount("wrong"))
            val form = store.state.value.connect!!
            assertEquals(ConnectStep.Account, form.step)
            assertEquals("calendar_sign_in", form.failure?.code)
            // What was typed stays for the next try; only the password is the screen's.
            assertEquals("cloud.example.com", form.url)
            assertFalse(form.busy)
            assertFalse(
                store.state.value
                    .toString()
                    .contains("wrong"),
            )
        }

    private fun edit(
        store: CalendarStore,
        url: String,
        user: String,
    ) = store.edit { it.copy(url = url, username = user) }

    @Test
    fun aNewCalendarIsCreatedOnceEvenWhenTheStepIsPassedTwice() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            assertEquals(
                ConnectStep.Scope,
                store.state.value.connect
                    ?.step,
            )
            // The account has a calendar called "Todos" already: the new one is numbered, not a duplicate.
            assertEquals(CalendarNotice.CalendarCreated("Todos 2"), store.state.value.notice)
            store.back()
            store.chooseCalendar()
            assertEquals(1, fake.calendarCreates)
            assertEquals(
                "https://c/todos 2/",
                store.state.value.connect
                    ?.chosen,
            )
        }

    @Test
    fun anExistingCalendarIsUsedAsItIsAndNothingIsCreated() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            store.signedIn(fake)
            store.edit { it.copy(chosen = personal.url) }
            store.chooseCalendar()
            assertEquals(0, fake.calendarCreates)
            assertEquals(
                ConnectStep.Scope,
                store.state.value.connect
                    ?.step,
            )
        }

    @Test
    fun theScopeStepMakesTheLinkOnceAndAlwaysEndsOnAPreviewToRead() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            val form = store.state.value.connect!!
            assertEquals(ConnectStep.Review, form.step)
            assertEquals("pv-1", form.preview?.id)
            // Back and forward again reads again but never makes a second link.
            store.back()
            store.chooseScope()
            assertEquals(1, fake.linkCreates)
            assertEquals(2, fake.previews)
            assertTrue(fake.starts.isEmpty())
        }

    @Test
    fun startingSendsTheReadPreviewAndTheChoicesAndClosesTheFlow() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            store.edit { it.copy(existing = "from_today") }
            store.start()
            assertEquals(CalendarStartRequest("pv-1", "from_today", false), fake.starts.single())
            assertNull(store.state.value.connect)
            assertEquals(CalendarNotice.Started, store.state.value.notice)
        }

    @Test
    fun aStalePreviewIsReadAgainAndStaysForThePersonToReadBeforeStarting() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            fake.failStart = ApiError.Detail("The preview changed.", 409, "preview_stale")
            fake.previewId = "pv-2"
            store.start()
            val form = store.state.value.connect!!
            assertEquals(ConnectStep.Review, form.step)
            assertEquals("pv-2", form.preview?.id)
            assertEquals(PreviewStale.Moved, form.stale)
            assertNull(form.failure)
            // The next start names the new reading.
            fake.failStart = null
            store.start()
            assertEquals("pv-2", fake.starts.last().previewId)
            assertNull(store.state.value.connect)
        }

    @Test
    fun anotherRefusalOfTheStartKeepsTheFlowAndShowsTheCode() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            fake.failStart = ApiError.Detail("Taken.", 409, "calendar_taken")
            store.start()
            assertEquals(
                "calendar_taken",
                store.state.value.connect
                    ?.failure
                    ?.code,
            )
            assertNull(
                store.state.value.connect!!
                    .stale,
            )
        }

    @Test
    fun leavingTheFlowTakesDownALinkThatNeverStarted() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            store.cancelConnect()
            assertEquals(Triple("k1", false, false), fake.disconnects.single())
            assertNull(store.state.value.connect)
        }

    @Test
    fun disconnectingShowsTheServersCountBeforeAnythingIsRemoved() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.load()
            store.askDisconnect(link())
            val dialog = store.state.value.dialog as CalendarDialog.Disconnect
            assertEquals(40, dialog.events)
            // Only the counting dry run has gone out so far.
            assertEquals(listOf(Triple("k1", true, true)), fake.disconnects)
            store.confirmDisconnect(removeEvents = true)
            assertEquals(Triple("k1", true, false), fake.disconnects.last())
            assertNull(store.state.value.dialog)
            assertEquals(CalendarNotice.Disconnected(true), store.state.value.notice)
        }

    @Test
    fun aLinkThatNeverStartedNeedsNoCountToBeDisconnected() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            store.askDisconnect(link(CalendarLinkState.Preview))
            assertEquals(0, (store.state.value.dialog as CalendarDialog.Disconnect).events)
            assertTrue(fake.disconnects.isEmpty())
        }

    @Test
    fun undoSinceCountsFirstAndConfirmingNamesTheChosenPointAndOneChangeId() =
        runTest {
            val fake = Fake(overviewOf(link()))
            fake.lines =
                listOf(
                    CalendarActivityLine("x1", text = "Moved A", changeId = "c1", seqBefore = 4),
                    CalendarActivityLine("x2", text = "Calendar only", seqBefore = null),
                    CalendarActivityLine("x3", text = "Moved B", changeId = "c3", seqBefore = 9),
                )
            val store = store(fake)
            store.askUndoSince(link())
            val dialog = store.state.value.dialog as CalendarDialog.UndoSince
            assertEquals(listOf("x1", "x3"), dialog.lines.map { it.id })
            // Confirming before the counts are in does nothing.
            store.confirmUndoSince()
            assertTrue(fake.undos.isEmpty())
            store.countUndoSince(dialog.lines.last())
            assertEquals(CalendarUndoRequest(9, dryRun = true), fake.undos.single())
            assertEquals(3, (store.state.value.dialog as CalendarDialog.UndoSince).counts?.changes)
            store.confirmUndoSince()
            assertEquals(CalendarUndoRequest(9, dryRun = false, changeId = "new-id"), fake.undos.last())
            assertNull(store.state.value.dialog)
            assertEquals(CalendarNotice.SinceUndone(3), store.state.value.notice)
        }

    @Test
    fun undoingOneLineTakesBackThatChangeUnderANewId() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.undoLine(link(), CalendarActivityLine("x1", text = "Moved A", changeId = "c1", seqBefore = 4))
            assertEquals("c1" to "new-id", fake.undone.single())
            assertEquals(CalendarNotice.LineUndone, store.state.value.notice)
            // A line the calendar made alone has no change to take back.
            store.undoLine(link(), CalendarActivityLine("x2", text = "Calendar only"))
            assertEquals(1, fake.undone.size)
        }

    @Test
    fun aStoppedLinkIsSettledWithTheStoppedPlanOrAFreshOneWhenThereIsNone() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            val stopped = CalendarPreview("stopped-1", "k1", removes = 90)
            val guard = link(CalendarLinkState.Held, CalendarHold("guard", "Too many removals.", preview = stopped))
            store.settleHold(guard, apply = false)
            assertEquals(CalendarResolveRequest("stopped-1", "keep_todos", null), fake.resolves.last())
            val locked = link(CalendarLinkState.Held, CalendarHold("list_locked", "The list is locked."))
            store.settleHold(locked, apply = true)
            assertEquals(CalendarResolveRequest("pv-1", "apply", null), fake.resolves.last())
        }

    @Test
    fun makingATodoFromAnEventNamesThatEventOnAFreshPlan() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.makeTodo(link(), "uid-7")
            assertEquals(CalendarResolveRequest("pv-1", "apply", listOf("uid-7")), fake.resolves.single())
            assertEquals(null to listOf("uid-7"), fake.previewCalls.single())
            assertEquals(CalendarNotice.MadeTodo(null), store.state.value.notice)
        }

    @Test
    fun aSyncThatFindsOneRunningSaysSoAndAFailureCarriesItsError() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            fake.syncStatus = "busy"
            store.syncNow(link())
            assertEquals(CalendarNotice.SyncBusy, store.state.value.notice)
            store.noticeShown()
            fake.syncStatus = "failed"
            store.syncNow(link())
            assertTrue(store.state.value.notice is CalendarNotice.SyncFailed)
        }

    @Test
    fun aRefusedActionIsKeptOnTheLinkItBelongsToAndClearsOnTheNextTry() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            fake.failSync = ApiError.Detail("Another check is running.", 409, "busy")
            store.syncNow(link())
            assertEquals(
                "busy",
                store.state.value.failures["k1"]
                    ?.code,
            )
            assertTrue(
                store.state.value.busy
                    .isEmpty(),
            )
            fake.failSync = null
            store.syncNow(link())
            assertTrue(
                store.state.value.failures
                    .isEmpty(),
            )
            assertEquals(CalendarNotice.Synced, store.state.value.notice)
        }

    @Test
    fun aNewPasswordIsSentAndNotKept() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            assertTrue(store.updatePassword(account, "fresh-not-real"))
            assertEquals(CalendarNotice.PasswordUpdated, store.state.value.notice)
            assertFalse(
                store.state.value
                    .toString()
                    .contains("fresh-not-real"),
            )
        }

    @Test
    fun aMadeTodoIsSaidOnlyWhenTheAnswersOwnLinkNoLongerLeavesTheEventAlone() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            val left =
                CalendarLeftAloneGroup(
                    "existing_at_start",
                    1,
                    listOf(CalendarLeftAloneItem("uid-7", "Dentist", importable = true)),
                )
            val still = link().copy(leftAlone = listOf(left))
            fake.resolveLink = still
            store.makeTodo(still, "uid-7")
            assertEquals(CalendarNotice.NoTodoMade("Dentist"), store.state.value.notice)
            fake.resolveLink = link()
            store.makeTodo(still, "uid-7")
            assertEquals(CalendarNotice.MadeTodo("Dentist"), store.state.value.notice)
        }

    @Test
    fun choosingWhatHappensToExistingEventsReadsThePreviewForThatChoice() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            store.chooseExisting("from_today")
            assertEquals("from_today" to null, fake.previewCalls.last())
            assertEquals(
                "from_today",
                store.state.value.connect
                    ?.existing,
            )
            // The same choice again reads nothing.
            val reads = fake.previews
            store.chooseExisting("from_today")
            assertEquals(reads, fake.previews)
        }

    @Test
    fun theChoiceStaysOfferedOnceAPreviewHasHadSomethingToImport() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            assertEquals(
                0,
                store.state.value.connect
                    ?.offered,
            )
            store.edit { it.copy(offered = 3) }
            store.refreshPreview()
            assertEquals(
                3,
                store.state.value.connect
                    ?.offered,
            )
        }

    @Test
    fun aRefusalThatOnlyBringsInThePersonsOwnChoiceIsNotCalledTheCalendarMoving() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            store.edit { it.copy(existing = "from_today") }
            fake.failStart = ApiError.Detail("The preview changed.", 409, "preview_stale")
            val withImports = CalendarPreview("pv-3", "k1", effects = listOf(CalendarEffect("import", "t1")))
            fake.previewOverride = withImports
            store.start()
            assertEquals(
                PreviewStale.Chosen,
                store.state.value.connect
                    ?.stale,
            )
        }

    @Test
    fun carryingOnWithAStoredAccountReadsItsCalendarsAndBackLeavesTheFlow() =
        runTest {
            val fake = Fake(overviewOf())
            fake.calendars = listOf(todosCalendar)
            val store = store(fake)
            store.openConnect("l1")
            store.continueWith(account)
            val form = store.state.value.connect!!
            assertEquals(ConnectStep.Calendar, form.step)
            assertTrue(form.fromAccount)
            assertEquals(listOf(todosCalendar), form.calendars)
            assertEquals("Todos 2", CalendarRows.newCalendarName(listOf("Todos")))
            assertEquals("Todos 3", CalendarRows.newCalendarName(listOf("todos", "Todos 2")))
        }

    @Test
    fun aRefusedStoredPasswordAtStepTwoIsReplacedInPlaceAndTheCalendarsAreReadAgain() =
        runTest {
            val fake = Fake(overviewOf())
            fake.calendars = listOf(todosCalendar)
            val store = store(fake)
            store.openConnect("l1")
            store.continueWith(account)
            fake.failUpdateAccount = ApiError.Detail("Refused.", 400, "calendar_sign_in")
            assertFalse(store.renewPassword("wrong-not-real"))
            assertEquals(
                "calendar_sign_in",
                store.state.value.connect
                    ?.failure
                    ?.code,
            )
            fake.failUpdateAccount = null
            assertTrue(store.renewPassword("right-not-real"))
            assertEquals(listOf("a1", "a1"), fake.accountUpdates)
            assertNull(
                store.state.value.connect
                    ?.failure,
            )
            assertFalse(
                store.state.value
                    .toString()
                    .contains("right-not-real"),
            )
        }

    @Test
    fun anotherListOrTagAfterTheBackFromThePreviewReplacesTheUnstartedLink() =
        runTest {
            val fake = Fake(overviewOf())
            val store = store(fake)
            store.signedIn(fake)
            store.chooseCalendar()
            store.chooseScope()
            store.back()
            // Same list and tag: the link stays.
            store.chooseScope()
            assertEquals(1, fake.linkCreates)
            assertTrue(fake.disconnects.isEmpty())
            store.back()
            store.edit { it.copy(tag = "#Errands") }
            store.chooseScope()
            assertEquals(2, fake.linkCreates)
            assertEquals(Triple("k1", false, false), fake.disconnects.single())
            assertEquals("Errands", fake.created.last().tag)
        }

    @Test
    fun aHoldSettledOutOfDateDrawsTheNewPassAndTheNextPressNamesIt() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            val guard =
                link(
                    CalendarLinkState.Held,
                    CalendarHold("guard", "Too many removals.", preview = CalendarPreview("old", "k1")),
                )
            fake.failResolve = ApiError.Detail("Changed.", 409, "preview_stale")
            fake.previewId = "new"
            store.settleHold(guard, apply = false)
            assertEquals(
                "new",
                store.state.value.holdPreviews["k1"]
                    ?.id,
            )
            assertEquals(
                "preview_stale",
                store.state.value.failures["k1"]
                    ?.code,
            )
            fake.failResolve = null
            store.settleHold(guard, apply = false)
            assertEquals("new", fake.resolves.last().previewId)
            assertTrue(
                store.state.value.holdPreviews
                    .isEmpty(),
            )
        }

    @Test
    fun aNewPasswordIsProvenByACheckOfTheAccountsRunningLinks() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            store.load()
            fake.syncStatus = "failed"
            assertTrue(store.updatePassword(account, "fresh-not-real"))
            assertEquals(listOf("sync"), fake.calls)
            assertTrue(store.state.value.notice is CalendarNotice.SyncFailed)
        }

    @Test
    fun theHoldsApplyButtonSaysWhatItDoesToTheTodos() {
        fun plan(
            vararg kinds: String,
        ) = CalendarPreview("p", effects = kinds.map { CalendarEffect(it, "t") }, effectsTotal = kinds.size)
        assertEquals(CalendarRows.Apply.Stopped, CalendarRows.applyOf(null))
        assertEquals(CalendarRows.Apply.TakeDayOff(2), CalendarRows.applyOf(plan("unschedule", "unschedule")))
        assertEquals(CalendarRows.Apply.Delete(1), CalendarRows.applyOf(plan("delete")))
        assertEquals(CalendarRows.Apply.Change(2), CalendarRows.applyOf(plan("delete", "move")))
        // Effects cut short of their total are not all of one kind for sure.
        assertEquals(
            CalendarRows.Apply.Change(9),
            CalendarRows.applyOf(
                CalendarPreview("p", effects = listOf(CalendarEffect("unschedule", "t")), effectsTotal = 9),
            ),
        )
        assertTrue(CalendarRows.resolvable("guard"))
        assertFalse(CalendarRows.resolvable("list_locked"))
    }

    @Test
    fun applyingAStoppedPlanSaysHowManyTodosItChangedAndOpensTheRecentChanges() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            val plan =
                CalendarPreview(
                    "stopped-1",
                    "k1",
                    effects = List(7) { CalendarEffect("unschedule", "t$it") },
                    effectsTotal = 7,
                )
            val guard = link(CalendarLinkState.Held, CalendarHold("guard", "Too many removals.", preview = plan))
            store.settleHold(guard, apply = true)
            assertEquals(CalendarNotice.Resolved(7), store.state.value.notice)
            assertEquals("k1", store.state.value.reveal)
            store.revealed()
            assertNull(store.state.value.reveal)
            // Keeping the todos changes none and has nothing to reveal.
            store.settleHold(guard, apply = false)
            assertEquals(CalendarNotice.Resolved(0), store.state.value.notice)
            assertNull(store.state.value.reveal)
        }

    @Test
    fun aLinkIsStalledOnlyWhileItShouldBeRunningAndTheServerSaysSo() {
        val since = "2026-12-22T01:00:00+00:00"
        assertTrue(CalendarRows.stalled(link().copy(stalledSince = since)))
        assertFalse(CalendarRows.stalled(link()))
        assertFalse(CalendarRows.stalled(link(CalendarLinkState.Paused).copy(stalledSince = since)))
    }

    @Test
    fun anActivityLineHasItsTimeInThePersonsZoneAndWhatCanBeTakenBackComesFirst() {
        val zone = ZoneId.of("Europe/Berlin")
        val today = LocalDate.of(2026, 12, 22)
        assertEquals("Tue 22 Dec, 09:00", CalendarRows.timeWords("2026-12-22T08:00:00+00:00", zone, today))
        assertEquals("Sun 21 Dec 2025, 00:30", CalendarRows.timeWords("2025-12-20T23:30:00+00:00", zone, today))
        assertNull(CalendarRows.timeWords(null, zone, today))
        val written = CalendarActivityLine("w1", text = "Wrote 2 events")
        val changed = CalendarActivityLine("c1", text = "Moved", changeId = "x")
        val older = CalendarActivityLine("c2", text = "Renamed", changeId = "y")
        assertEquals(
            listOf("c1", "c2", "w1"),
            CalendarRows.activityOrder(listOf(written, changed, older)).map { it.id },
        )
        assertEquals(zone, CalendarRows.zoneOf("Europe/Berlin"))
    }

    @Test
    fun theKindsOfAStoppedPlanAreCountedOnlyWhenEveryEffectIsListed() {
        fun plan(
            total: Int,
            vararg kinds: String,
        ) = CalendarPreview("p", effects = kinds.map { CalendarEffect(it, "t") }, effectsTotal = total)
        assertEquals(
            listOf("unschedule" to 2, "skip" to 1),
            CalendarRows.kindCounts(plan(3, "unschedule", "skip", "unschedule")),
        )
        assertTrue(CalendarRows.kindCounts(plan(9, "unschedule")).isEmpty())
        assertTrue(CalendarRows.kindCounts(null).isEmpty())
    }

    @Test
    fun theCalendarHoldingMostOfTheTodosEventsIsPreselectedUntilThePersonPicks() =
        runTest {
            val fake = Fake(overviewOf(link()))
            val store = store(fake)
            val old = CalendarInfo("https://c/old/", "Todos", items = 4, todoEvents = 3)
            val linked = CalendarInfo("https://c/linked/", "Linked", items = 9, todoEvents = 9, linked = true)
            fake.calendars = listOf(linked, personal, old)
            store.openConnect("l1")
            store.edit { it.copy(url = "cloud.example.com", username = "alex") }
            store.connectAccount("pw-not-real")
            assertEquals(
                "https://c/old/",
                store.state.value.connect
                    ?.chosen,
            )
            assertEquals(old, CalendarRows.recommended(fake.calendars))
            // None holds the todos' events: a new calendar stays the default.
            assertNull(CalendarRows.recommended(listOf(personal, linked)))
        }
}
