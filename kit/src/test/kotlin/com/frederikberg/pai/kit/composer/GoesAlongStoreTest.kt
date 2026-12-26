@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.Draft
import com.frederikberg.pai.contract.DraftWriteResult
import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemReport
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.OpenItemsResponse
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.drafts.DraftEntry
import com.frederikberg.pai.kit.drafts.DraftGateway
import com.frederikberg.pai.kit.drafts.DraftStore
import com.frederikberg.pai.kit.drafts.InMemoryDraftLines
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.openitems.OpenItemsRemote
import com.frederikberg.pai.kit.openitems.OpenItemsStore
import com.frederikberg.pai.kit.openitems.TransferTarget
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The server as far as what goes along needs it: who owns each thing, and the numbers the slot gives out. */
private class FakeServer :
    GoesAlongRemote,
    OpenItemsRemote {
    val items = LinkedHashMap<String, OpenItem>()
    val slotReports = LinkedHashMap<String, DynamicReport>()
    val calls = mutableListOf<String>()
    var refuse: ApiError? = null
    var hold: CompletableDeferred<Unit>? = null

    /** The number the next item gets on its way into the slot, or back. */
    var next = 1
    var renumber = false
    var sessionGone = false

    override suspend fun reports() = slotReports.values.toList()

    override suspend fun moveReport(
        id: String,
        to: ReportTransferTarget,
    ) {
        hold?.await()
        refuse?.let { throw it }
        calls += "report $id ${to::class.simpleName}"
        val into = to == ReportTransferTarget.NewSession
        if (into) slotReports[id] = DynamicReport(id, "Report $id") else slotReports.remove(id)
        items.values.filter { it.report?.id == id }.forEach { items[it.id] = owned(it, into) }
    }

    override suspend fun moveItem(
        id: String,
        to: TransferTarget,
    ): OpenItem {
        hold?.await()
        refuse?.let { throw it }
        calls += "item $id ${to::class.simpleName}"
        val item = owned(items.getValue(id), to == TransferTarget.NewSession)
        items[id] = if (sessionGone && to == TransferTarget.Nobody) item.copy(state = OpenItemState.Dismissed) else item
        return items.getValue(id)
    }

    private fun owned(
        item: OpenItem,
        intoSlot: Boolean,
    ): OpenItem =
        item.copy(
            owner = OpenItemOwner(if (intoSlot) OpenItemOwnerKind.New else OpenItemOwnerKind.Session, "old"),
            label = if (intoSlot && renumber) "D${next++}" else item.label,
        )

    override suspend fun reopenItem(id: String) {
        calls += "reopen $id"
    }

    override suspend fun reopen(id: String) = items.getValue(id)

    override suspend fun setArchived(
        id: String,
        archived: Boolean,
    ) = Unit

    override suspend fun list() = OpenItemsResponse(items.values.filter { it.state == OpenItemState.Open })

    override suspend fun listOfSession(sessionId: String) = OpenItemsResponse()

    override suspend fun pick(
        id: String,
        pick: String?,
    ) = items.getValue(id)

    override suspend fun dismiss(id: String) = items.getValue(id)

    override suspend fun todo(id: String) = items.getValue(id)

    override suspend fun transfer(
        id: String,
        to: TransferTarget,
    ) = moveItem(id, to)
}

private class SilentDrafts : DraftGateway {
    override suspend fun list() = emptyList<Draft>()

    override suspend fun put(
        key: String,
        entry: DraftEntry,
        deviceId: String,
    ): DraftWriteResult = throw ApiError.Transport("offline")
}

class GoesAlongStoreTest {
    private val server = FakeServer()
    private lateinit var drafts: DraftStore
    private lateinit var openItems: OpenItemsStore

    private suspend fun TestScope.store(): GoesAlongStore {
        drafts = DraftStore(backgroundScope, SilentDrafts(), "phone", io = StandardTestDispatcher(testScheduler))
        openItems =
            OpenItemsStore(
                server,
                backgroundScope,
                InMemoryDraftLines(),
                canDecide = { true },
                io = StandardTestDispatcher(testScheduler),
            )
        val store = GoesAlongStore(server, backgroundScope, drafts, openItems)
        store.refresh()
        return store
    }

    private fun question(
        id: String,
        label: String,
        report: String? = null,
    ) {
        server.items[id] =
            OpenItem(
                id = id,
                title = id,
                label = label,
                owner = OpenItemOwner(OpenItemOwnerKind.New),
                report = report?.let { OpenItemReport(it, "Report $it", "") },
            )
    }

    private val text: String get() = drafts.get(NEW_DRAFT_KEY).text

    private fun write(value: String) = drafts.setText(NEW_DRAFT_KEY, value)

    private fun garden() {
        server.slotReports["r"] = DynamicReport("r", "Garden")
        question("a", "D1", report = "r")
        question("b", "D2", report = "r")
    }

    @Test
    fun takingAReportOffTakesItsLinesAndUndoLeavesTheFieldAsItWas() =
        runTest {
            garden()
            val store = store()
            write("D1: South bed\nD2: Yes\nand mind the frost")

            val taken = store.takeOff(listOf(Thing("r", isReport = true))).await()
            assertEquals("and mind the frost", text)
            assertNull(taken.refusal)

            assertNull(taken.undo())
            assertEquals("D1: South bed\nD2: Yes\nand mind the frost", text)
        }

    @Test
    fun linesComeBackUnderTheNumbersTheItemsHaveNow() =
        runTest {
            garden()
            val store = store()
            write("D1: South bed\nD2: Yes\nand mind the frost")
            val taken = store.takeOff(listOf(Thing("r", isReport = true))).await()
            server.renumber = true
            server.next = 4

            write("$text\nand one more thing")
            taken.undo()

            assertEquals("and mind the frost\nand one more thing\nD4: South bed\nD5: Yes\n", text)
        }

    @Test
    fun aRefusedQuestionStaysWithItsLineAndSaysWhy() =
        runTest {
            question("q", "D3")
            val store = store()
            write("D3: the puzzle")
            server.refuse = ApiError.Detail("Its session is busy", 409)

            val taken = store.takeOff(listOf(Thing("q", isReport = false))).await()

            assertEquals("Its session is busy", taken.refusal)
            assertEquals(0, taken.count)
            assertEquals("D3: the puzzle", text)
            assertEquals(emptySet<String>(), store.state.value.leaving)
        }

    @Test
    fun aQuestionWhoseSessionIsGoneIsReopenedBeforeItComesBack() =
        runTest {
            question("q", "D3")
            val store = store()
            server.sessionGone = true

            val taken = store.takeOff(listOf(Thing("q", isReport = false))).await()
            assertEquals(1, taken.dismissed)
            taken.undo()

            assertEquals(listOf("item q Nobody", "reopen q", "item q NewSession"), server.calls)
        }

    @Test
    fun aSendWaitsForTheReportOnItsWayAndHearsItsRefusal() =
        runTest {
            val store = store()
            server.hold = CompletableDeferred()
            val join = store.join(DynamicReport("r", "Garden"))
            val send = async { store.settled(join) }
            runCurrent()
            assertEquals(false, send.isCompleted)

            server.refuse = ApiError.Transport("offline")
            server.hold!!.complete(Unit)

            assertEquals(
                "The report could not be added to your message (no connection). Nothing was sent.",
                send.await(),
            )
        }

    @Test
    fun aSendGivesUpOnAServerThatDoesNotAnswer() =
        runTest {
            garden()
            val store = store()
            server.hold = CompletableDeferred()
            store.takeOff(listOf(Thing("r", isReport = true)))
            val send = async { store.settled() }

            advanceTimeBy(GoesAlongStore.SETTLE_MS + 1)

            assertEquals(GoesAlongStore.SILENT, send.await())
        }

    @Test
    fun aReportTakenIntoTheMessageBringsItsItemsForItsLines() =
        runTest {
            question("a", "D1", report = "r")
            server.items["a"] = server.items.getValue("a").copy(owner = OpenItemOwner(OpenItemOwnerKind.None))
            val store = store()

            assertNull(store.join(DynamicReport("r", "Garden")).await())

            assertNotNull(
                openItems.state.value.slotItems
                    .singleOrNull(),
            )
        }
}
