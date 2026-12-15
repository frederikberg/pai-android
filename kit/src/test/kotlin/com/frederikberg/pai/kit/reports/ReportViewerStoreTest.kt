@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportFormat
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.ReportItem
import com.frederikberg.pai.contract.ReportItemKind
import com.frederikberg.pai.kit.drafts.InMemoryDraftLines
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.openitems.PickSaver
import com.frederikberg.pai.kit.openitems.decision
import com.frederikberg.pai.kit.openitems.sessionOwner
import com.frederikberg.pai.kit.openitems.suggestion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeViewerRemote(
    var report: DynamicReport,
) : ReportViewerRemote {
    val calls = mutableListOf<String>()
    var pickGate: CompletableDeferred<Unit>? = null
    var pickFailure: Throwable? = null

    override suspend fun get(id: String) = report

    override suspend fun page(id: String) = "<html></html>"

    override suspend fun markRead(
        id: String,
        version: Int,
        blocks: List<String>?,
    ): DynamicReport {
        calls += "read $version ${blocks.orEmpty()}"
        return report.copy(unread = false)
    }

    override suspend fun markUnread(id: String) = report.copy(unread = true)

    override suspend fun viewed(
        id: String,
        seconds: Int,
        version: Int?,
        progress: Double?,
    ) {
        calls += "viewed $seconds $version $progress"
    }

    override suspend fun vote(
        id: String,
        key: String,
        value: Int,
    ): ReportItem {
        calls += "vote $key $value"
        return ReportItem(key, ReportItemKind.Topic, vote = value)
    }

    override suspend fun setArchived(
        id: String,
        archived: Boolean,
    ) = report.copy(archived = archived)

    override suspend fun delete(id: String) {
        calls += "delete"
    }

    override suspend fun pick(
        itemId: String,
        pick: String?,
    ): OpenItem {
        calls += "pick $itemId $pick"
        pickFailure?.let { throw it }
        pickGate?.await()
        return reportItems().first { it.item?.id == itemId }.item!!.copy(pick = pick)
    }

    override suspend fun todo(itemId: String): OpenItem {
        calls += "todo $itemId"
        return reportItems().first { it.item?.id == itemId }.item!!.copy(state = OpenItemState.Todo)
    }

    override suspend fun dismiss(itemId: String) = error("not used")

    override suspend fun reopen(itemId: String) = error("not used")

    private fun reportItems() = report.items.orEmpty()
}

private val owner = sessionOwner("s1")
private val firstDecision = decision(1, owner)
private val firstSuggestion = suggestion(1, owner)

private fun report(
    format: DynamicReportFormat = DynamicReportFormat.Content,
    namespace: String? = null,
) = DynamicReport(
    id = "r1",
    title = "Layout",
    owner = owner,
    sessionId = "s1",
    format = format,
    namespace = namespace,
    version = 3,
    unread = true,
    items =
        listOf(
            ReportItem("decision-1", ReportItemKind.Decision, item = firstDecision),
            ReportItem("act-1", ReportItemKind.Act, item = firstSuggestion),
            ReportItem("topic-1", ReportItemKind.Topic),
        ),
    seen = listOf("f1"),
)

private fun TestScope.viewer(
    remote: FakeViewerRemote,
    drafts: InMemoryDraftLines = InMemoryDraftLines(),
    guest: Boolean = true,
    positions: ReportPositions = ReportPositions(),
    clock: () -> Long = { testScheduler.currentTime },
) = ReportViewerStore(
    "r1",
    remote,
    drafts,
    backgroundScope,
    PickSaver(backgroundScope, { id, pick -> remote.pick(id, pick) }),
    positions,
    guest,
    { true },
    clock,
)

class ReportViewerStoreTest {
    private fun delivered(store: ReportViewerStore): MutableList<String> =
        mutableListOf<String>().also { sink -> store.deliver = { sink += it } }

    private fun field(
        json: String,
        vararg path: String,
    ) = path.fold(Json.parseToJsonElement(json)) { at, name -> at.jsonObject[name]!! }.jsonPrimitive.content

    private fun ready(store: ReportViewerStore): String =
        store.receive(
            """{"protocol":"pai-report","version":2,"type":"ready"}""",
        )!!

    private fun pick(
        store: ReportViewerStore,
        key: String,
        answer: String?,
    ) = store.receive(
        """{"protocol":"pai-report","version":2,"type":"pick","key":"$key","answer":${answer?.let {
            "\"$it\""
        } ?: "null"}}""",
    )

    @Test
    fun `a tap on an option is stored on the item behind it and the page hears the saved state`() =
        runTest {
            val remote = FakeViewerRemote(report())
            val store = viewer(remote)
            store.load()
            val sent = delivered(store)
            assertEquals("open", field(ready(store), "items", "decision-1", "state"))

            pick(store, "decision-1", "yes")
            runCurrent()

            assertEquals(listOf("pick ${firstDecision.id} yes"), remote.calls)
            assertEquals("yes", field(sent.single(), "items", "decision-1", "pick"))
        }

    @Test
    fun `a pick the server cannot take yet is shown as picked and flagged until it lands`() =
        runTest {
            val remote = FakeViewerRemote(report()).apply { pickFailure = ApiError.Transport("offline", null) }
            val store = viewer(remote)
            store.load()
            val sent = delivered(store)

            pick(store, "decision-1", "no")
            advanceTimeBy(100)
            runCurrent()

            assertEquals(
                "no",
                store.state.value.report!!
                    .items!!
                    .first()
                    .item!!
                    .pick,
            )
            assertTrue(sent.any { field(it, "type") == "failed" && "Not saved yet" in field(it, "text") })
        }

    @Test
    fun `a todo carries the words in the open Other field`() =
        runTest {
            val remote = FakeViewerRemote(report())
            val store = viewer(remote)
            store.load()
            delivered(store)

            store.receive(
                """{"protocol":"pai-report","version":2,"type":"act","key":"act-1","action":"todo",""" +
                    """"note":"after the frost"}""",
            )
            runCurrent()

            assertEquals(
                listOf("pick ${firstSuggestion.id} after the frost", "todo ${firstSuggestion.id}"),
                remote.calls,
            )
        }

    @Test
    fun `a page published before the kit and a guest's report opened by the owner take no answers`() =
        runTest {
            val cases = listOf(report(format = DynamicReportFormat.Page) to true, report(namespace = "home") to false)
            cases.forEach { (row, guest) ->
                val remote = FakeViewerRemote(row)
                val store = viewer(remote, guest = guest)
                store.load()
                val sent = delivered(store)

                assertTrue(
                    Json
                        .parseToJsonElement(ready(store))
                        .jsonObject["items"]!!
                        .jsonObject
                        .isEmpty(),
                )
                pick(store, "decision-1", "yes")
                runCurrent()

                assertTrue(remote.calls.toString(), remote.calls.isEmpty())
                assertTrue(sent.isEmpty())
                assertNotNull(store.state.value.notice)
            }
        }

    @Test
    fun `an item names whether the owner's draft holds its line`() =
        runTest {
            val remote = FakeViewerRemote(report())
            val drafts = InMemoryDraftLines().also { it.type("s1", "D1: Rows\n") }
            val store = viewer(remote, drafts)
            store.load()
            runCurrent()

            val withPick =
                report().items!!.map {
                    if (it.key ==
                        "decision-1"
                    ) {
                        it.copy(item = firstDecision.copy(pick = "Rows"))
                    } else {
                        it
                    }
                }
            remote.report = report().copy(items = withPick)
            store.refresh()

            assertEquals("true", field(ready(store), "items", "decision-1", "in_message"))
            assertEquals("false", field(ready(store), "items", "act-1", "in_message"))
        }

    @Test
    fun `add to message writes the picked lines into the owner's draft`() =
        runTest {
            val picked =
                report().items!!.map {
                    if (it.key ==
                        "decision-1"
                    ) {
                        it.copy(item = firstDecision.copy(pick = "Rows"))
                    } else {
                        it
                    }
                }
            val drafts = InMemoryDraftLines().also { it.type("s1", "typed above\n") }
            val store = viewer(FakeViewerRemote(report().copy(items = picked)), drafts)
            store.load()
            runCurrent()

            store.addToMessage()

            assertEquals(listOf("typed above", "D1: Rows"), drafts.linesOf("s1"))
        }

    @Test
    fun `the time on screen and how far the reader got are recorded once, and the report counts as read`() =
        runTest {
            val remote = FakeViewerRemote(report())
            val positions = ReportPositions()
            val store = viewer(remote, positions = positions)
            store.load()
            store.appeared()
            runCurrent()
            store.receive("""{"protocol":"pai-report","version":2,"type":"blocks","blocks":["a1"]}""")
            store.receive("""{"protocol":"pai-report","version":2,"type":"position","y":300,"progress":0.6}""")
            runCurrent()
            testScheduler.advanceTimeBy(7_000)
            store.leave()
            store.leave()

            assertEquals(listOf("read 3 []", "read 3 [a1]", "viewed 7 3 0.6"), remote.calls)
            assertFalse(
                store.state.value.report!!
                    .unread,
            )
            assertEquals(300.0, positions["r1"])
            assertEquals(300.0, field(ready(store), "position").toDouble(), 0.0)
        }

    @Test
    fun `a thumb is stored and the page hears it`() =
        runTest {
            val remote = FakeViewerRemote(report())
            val store = viewer(remote)
            store.load()
            val sent = delivered(store)

            store.receive("""{"protocol":"pai-report","version":2,"type":"vote","key":"topic-1","value":1}""")
            runCurrent()

            assertEquals(listOf("vote topic-1 1"), remote.calls)
            assertEquals("1", field(sent.single(), "items", "topic-1", "vote"))
        }
}
