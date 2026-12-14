@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportsResponse
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun report(
    id: String,
    unread: Boolean = true,
    archived: Boolean = false,
) = DynamicReport(
    id = id,
    title = "Report $id",
    unread = unread,
    archived = archived,
    createdAt = "2026-11-${20 - id.removePrefix("r").toInt()}T09:00:00+00:00",
)

private class FakeRemote : ReportsRemote {
    var reports: List<DynamicReport> = emptyList()
    val listed = mutableListOf<Pair<ReportListQuery, String?>>()
    val calls = mutableListOf<String>()
    var gate: CompletableDeferred<Unit>? = null
    var failWrites: ApiError? = null

    override suspend fun list(
        query: ReportListQuery,
        before: String?,
    ): DynamicReportsResponse {
        listed += query to before
        val answer = DynamicReportsResponse(reports)
        gate?.await()
        return answer
    }

    private fun write(call: String) {
        calls += call
        failWrites?.let { throw it }
    }

    override suspend fun markRead(report: DynamicReport): DynamicReport {
        write("read ${report.id}")
        return report.copy(unread = false)
    }

    override suspend fun markUnread(id: String): DynamicReport {
        write("unread $id")
        return report(id, unread = true)
    }

    override suspend fun markAllRead() = write("read-all")

    override suspend fun setArchived(
        id: String,
        archived: Boolean,
    ): DynamicReport {
        write("archive $id $archived")
        return report(id, archived = archived)
    }

    override suspend fun delete(id: String) = write("delete $id")

    override suspend fun transfer(
        id: String,
        target: ReportTransferTarget,
    ): DynamicReport {
        write("transfer $id $target")
        return report(id)
    }
}

class ReportListStoreTest {
    private fun TestScope.store(
        remote: FakeRemote,
        settings: ReportListSettings = InMemoryReportListSettings(),
        signal: MutableSharedFlow<Unit> = MutableSharedFlow(),
    ) = ReportListStore(remote, backgroundScope, settings, signal)

    @Test
    fun aSlowerReadForFiltersSinceChangedNeverOverwritesTheNewerOne() =
        runTest {
            val remote = FakeRemote().apply { reports = listOf(report("r1")) }
            val store = store(remote)
            val gate = CompletableDeferred<Unit>()
            remote.gate = gate
            val slow = launch { store.refresh() }
            runCurrent()
            remote.gate = null
            remote.reports = listOf(report("r2"))
            store.setQuery(ReportListQuery(view = ReportListView.Unread))
            gate.complete(Unit)
            slow.join()
            assertEquals(
                listOf("r2"),
                store.state.value.reports
                    .map { it.id },
            )
            assertFalse(store.state.value.loading)
        }

    @Test
    fun aRefreshKeepsTheRowsShownWhileItReadsAndAChangeOfFiltersEmptiesThem() =
        runTest {
            val remote = FakeRemote().apply { reports = listOf(report("r1"), report("r2")) }
            val store = store(remote)
            store.refresh()
            val gate = CompletableDeferred<Unit>()
            remote.gate = gate
            val refreshing = launch { store.refresh() }
            runCurrent()
            assertEquals(2, store.state.value.reports.size)
            assertTrue(store.state.value.loading)
            gate.complete(Unit)
            refreshing.join()

            remote.gate = CompletableDeferred()
            val changing = launch { store.setQuery(ReportListQuery(types = listOf("pai"))) }
            runCurrent()
            assertEquals(0, store.state.value.reports.size)
            assertFalse(store.state.value.loaded)
            changing.cancel()
        }

    @Test
    fun theViewAndTheTypesAreKeptAndTheSearchTextIsNot() =
        runTest {
            val remote = FakeRemote()
            val settings = InMemoryReportListSettings()
            store(remote, settings).setQuery(ReportListQuery(ReportListView.Archive, listOf("pai"), "tomato"))
            assertEquals(ReportListView.Archive, settings.view)
            assertEquals(listOf("pai"), settings.types)
            assertEquals(
                ReportListQuery(ReportListView.Archive, listOf("pai")),
                store(remote, settings).state.value.query,
            )
        }

    @Test
    fun archivingTakesTheRowOutOfTheViewAndReadsTheListAgain() =
        runTest {
            val remote = FakeRemote().apply { reports = listOf(report("r1"), report("r2")) }
            val store = store(remote)
            store.refresh()
            remote.reports = listOf(report("r2"))
            store.setArchived("r1", true)
            assertEquals(listOf("archive r1 true"), remote.calls)
            assertEquals(
                listOf("r2"),
                store.state.value.reports
                    .map { it.id },
            )
        }

    @Test
    fun markAllReadIsOneCallOnlyWhileNothingNarrowsTheList() =
        runTest {
            val remote =
                FakeRemote().apply {
                    reports =
                        listOf(
                            report("r1"),
                            report("r2", unread = false),
                            report("r3"),
                        )
                }
            val store = store(remote)
            store.refresh()
            store.markAllRead()
            assertEquals(listOf("read-all"), remote.calls)

            remote.calls.clear()
            store.setQuery(ReportListQuery(types = listOf("pai")))
            store.markAllRead()
            assertEquals(listOf("read r1", "read r3"), remote.calls)
        }

    @Test
    fun aRefusedWriteIsSaidAndTheListIsReadAgainAnyway() =
        runTest {
            val remote = FakeRemote().apply { reports = listOf(report("r1")) }
            val store = store(remote)
            store.refresh()
            remote.failWrites = ApiError.Detail("This report belongs to another namespace's reader", 403)
            val moved = store.transfer("r1", ReportTransferTarget.Nobody)
            assertFalse(moved)
            assertEquals("This report belongs to another namespace's reader", store.state.value.error)
            assertEquals(2, remote.listed.size)
        }

    @Test
    fun theReportsSignalReadsTheListAgain() =
        runTest {
            val remote = FakeRemote().apply { reports = listOf(report("r1")) }
            val signal = MutableSharedFlow<Unit>()
            val store = store(remote, signal = signal)
            runCurrent()
            signal.emit(Unit)
            runCurrent()
            assertEquals(
                listOf("r1"),
                store.state.value.reports
                    .map { it.id },
            )
        }

    @Test
    fun theNextPageIsAskedFromTheOldestRowAndNeverRepeatsOne() =
        runTest {
            val remote = FakeRemote().apply { reports = (1..ReportListStore.PAGE_SIZE).map { report("r$it") } }
            val store = store(remote)
            store.refresh()
            assertTrue(store.state.value.hasMore)
            remote.reports = listOf(report("r100"), report("r101"))
            store.loadMore()
            assertEquals(remote.listed.last().second, report("r100").createdAt)
            assertEquals(ReportListStore.PAGE_SIZE + 1, store.state.value.reports.size)
            assertFalse(store.state.value.hasMore)
        }
}
