@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.AlertTransition
import com.frederikberg.pai.contract.NotificationAlert
import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.NotificationSummary
import com.frederikberg.pai.contract.NotificationsReadResponse
import com.frederikberg.pai.contract.NotificationsResponse
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.contract.SseNotificationEvent
import com.frederikberg.pai.kit.api.ScheduledChoice
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun kindInfo(
    id: String,
    inFeed: Boolean = true,
    wire: NotificationKind? = null,
) = NotificationKindInfo(
    id = id,
    label =
        id.replaceFirstChar {
            it.uppercase()
        },
    everywhereKey = "notify_$id",
    inFeed = inFeed,
    kinds = listOfNotNull(wire),
)

private val OWNER_KINDS =
    listOf(
        kindInfo("sessions", true, NotificationKind.Agent),
        kindInfo("alerts", true, NotificationKind.Alert),
        kindInfo("todos", true, NotificationKind.Todo),
        kindInfo("reports", true, NotificationKind.Report),
        kindInfo("alarm", false),
    )

private val GUEST_KINDS = OWNER_KINDS.filter { it.id in setOf("sessions", "todos", "reports", "alarm") }

private fun row(
    id: String,
    channel: String = "sessions",
    read: Boolean = false,
    scheduled: Boolean = false,
) = PaiNotification(
    id = id,
    kind =
        when (channel) {
            "alerts" -> NotificationKind.Alert
            "todos" -> NotificationKind.Todo
            "reports" -> NotificationKind.Report
            else -> NotificationKind.Agent
        },
    channel = channel,
    title = "Row $id",
    createdAt = "2026-11-20T09:00:00+00:00",
    readAt = if (read) "2026-11-20T10:00:00+00:00" else null,
    taskName = if (scheduled) "task" else null,
    alert =
        if (channel ==
            "alerts"
        ) {
            NotificationAlert(key = "k$id", transition = AlertTransition("raised"), active = true)
        } else {
            null
        },
)

private data class ListCall(
    val limit: Int,
    val beforeId: String?,
    val channel: String?,
    val scheduled: ScheduledChoice?,
    val unreadOnly: Boolean,
)

/** A server holding rows, answering the way the real one filters them. */
private class FakeRemote(
    var rows: List<PaiNotification> = emptyList(),
    var kinds: List<NotificationKindInfo> = OWNER_KINDS,
) : NotificationsRemote {
    val listCalls = mutableListOf<ListCall>()
    val writes = mutableListOf<String>()
    var refuse: ApiError? = null
    var kindsFail = false

    private fun unreadBy(channel: String) = rows.count { it.readAt == null && it.channel == channel }

    private fun counts() = OWNER_KINDS.filter { it.inFeed }.associate { it.id to unreadBy(it.id) }

    override suspend fun list(
        limit: Int,
        beforeId: String?,
        channel: String?,
        scheduled: ScheduledChoice?,
        unreadOnly: Boolean,
    ): NotificationsResponse {
        listCalls += ListCall(limit, beforeId, channel, scheduled, unreadOnly)
        val matching =
            rows
                .filter { channel == null || it.channel == channel }
                .filter { scheduled == null || (it.taskName != null) == (scheduled == ScheduledChoice.Only) }
                .filter { !unreadOnly || it.readAt == null }
                .dropWhile { beforeId != null && it.id != beforeId }
                .let { if (beforeId != null) it.drop(1) else it }
        return NotificationsResponse(
            unread = rows.count { it.readAt == null },
            unreadByChannel = counts(),
            hasMore = matching.size > limit,
            notifications = matching.take(limit),
        )
    }

    override suspend fun get(id: String) = rows.first { it.id == id }

    override suspend fun summary() = NotificationSummary(rows.count { it.readAt == null }, counts())

    override suspend fun kinds(): List<NotificationKindInfo> {
        if (kindsFail) throw ApiError.Transport("offline")
        return kinds
    }

    private fun write(call: String) {
        writes += call
        refuse?.let { throw it }
    }

    override suspend fun markRead(ids: List<String>) {
        write("read ${ids.joinToString(",")}")
        rows = rows.map { if (it.id in ids) it.copy(readAt = "2026-11-20T11:00:00+00:00") else it }
    }

    override suspend fun markUnread(ids: List<String>) {
        write("unread ${ids.joinToString(",")}")
        rows = rows.map { if (it.id in ids) it.copy(readAt = null) else it }
    }

    override suspend fun markAllRead(
        channel: String?,
        scheduled: ScheduledChoice?,
    ): NotificationsReadResponse {
        write("read-all channel=$channel scheduled=${scheduled?.wire}")
        val hit =
            rows.filter {
                it.readAt == null &&
                    (channel == null || it.channel == channel) &&
                    (scheduled == null || (it.taskName != null) == (scheduled == ScheduledChoice.Only))
            }
        rows = rows.map { if (it in hit) it.copy(readAt = "2026-11-20T11:00:00+00:00") else it }
        return NotificationsReadResponse(hit.size, hit.map { it.id })
    }
}

class NotificationsStoreTest {
    private suspend fun TestScope.store(
        remote: FakeRemote,
        memory: FilterMemory = InMemoryFilterMemory(),
        owner: Boolean = true,
        pageSize: Int = 3,
    ) = NotificationsStore(remote, backgroundScope, memory, pageSize).also {
        it.setAttached(true)
        // The store learns the owner's role from the person's capabilities before its first read.
        it.setScheduledSource(owner)
    }

    private val mixed =
        listOf(
            row("n1", "sessions"),
            row("n2", "todos"),
            row("n3", "reports"),
            row("n4", "sessions", scheduled = true),
            row("n5", "alerts"),
            row("n6", "sessions", read = true),
        )

    @Test
    fun theChipsAreTheServedKindsThatHaveRowsInTheInbox() =
        runTest {
            val store = store(FakeRemote(mixed))
            store.ensureLoaded()
            assertEquals(
                listOf("sessions", "alerts", "todos", "reports"),
                store.state.value.feedKinds
                    .map { it.id },
            )
        }

    @Test
    fun theLastFilterIsKeptAndComesBackOnTheNextStart() =
        runTest {
            val memory = InMemoryFilterMemory()
            val first = store(FakeRemote(mixed), memory)
            first.ensureLoaded()
            first.setKind("reports")
            first.setUnreadOnly(true)

            val remote = FakeRemote(mixed)
            val second = store(remote, memory)
            second.ensureLoaded()
            assertEquals(NotificationFilter("reports", SourceChoice.Any, true), second.state.value.filter)
            // The remembered list is the first one read: no All list loaded and discarded first.
            assertEquals(listOf("reports"), remote.listCalls.map { it.channel })
        }

    @Test
    fun aKindThePersonIsNotServedReadsAsAllAndIsNotForgotten() =
        runTest {
            val memory = InMemoryFilterMemory(kindId = "alerts")
            val guestRemote = FakeRemote(mixed.filter { it.channel != "alerts" }, GUEST_KINDS)
            val guest = store(guestRemote, memory, owner = false)
            guest.ensureLoaded()
            assertEquals(NotificationFilter.ALL, guest.state.value.filter.kindId)
            assertEquals(listOf<String?>(null), guestRemote.listCalls.map { it.channel })
            assertEquals("alerts", memory.kindId)

            val owner = store(FakeRemote(mixed), memory)
            owner.ensureLoaded()
            assertEquals("alerts", owner.state.value.filter.kindId)
        }

    @Test
    fun theSessionsSourceChoiceIsTheOwnersAndIsSentOnlyUnderSessions() =
        runTest {
            val remote = FakeRemote(mixed)
            val store = store(remote)
            store.ensureLoaded()
            store.setKind("sessions")
            store.setSource(SourceChoice.Scheduled)
            assertEquals(ListCall(3, null, "sessions", ScheduledChoice.Only, false), remote.listCalls.last())
            assertEquals(
                listOf("n4"),
                store.state.value.rows
                    .map { it.id },
            )

            store.setKind("todos")
            assertEquals(null, remote.listCalls.last().scheduled)
            assertFalse(store.state.value.offersSourceChoice)

            val guestRemote = FakeRemote(mixed, GUEST_KINDS)
            val guest = store(guestRemote, InMemoryFilterMemory("sessions", SourceChoice.Scheduled), owner = false)
            guest.ensureLoaded()
            assertNull(guestRemote.listCalls.last().scheduled)
        }

    @Test
    fun markingTheShownRowsReadFollowsTheFilterAndUndoGivesBackExactlyThoseRows() =
        runTest {
            val remote = FakeRemote(mixed)
            val store = store(remote)
            store.ensureLoaded()
            store.setKind("sessions")

            val change = store.markShownRead()!!
            assertEquals("read-all channel=sessions scheduled=null", remote.writes.single())
            assertEquals(listOf("n1", "n4"), change.ids)
            // The other kinds keep their unread rows, and the counts follow.
            assertEquals(3, store.state.value.unread)
            assertEquals(0, store.state.value.unreadByChannel["sessions"])
            assertEquals(1, store.state.value.unreadByChannel["todos"])
            assertTrue(remote.rows.first { it.id == "n2" }.readAt == null)

            assertTrue(store.undoMarkRead(change.ids))
            assertEquals("unread n1,n4", remote.writes.last())
            assertEquals(5, store.state.value.unread)
            // Only the rows the mark changed come back; n6 was read before it.
            assertEquals(
                listOf("n1", "n4"),
                store.state.value.rows
                    .filter { it.readAt == null }
                    .map { it.id },
            )
        }

    @Test
    fun aRefusedMarkReadLeavesEverythingAsItWasAndSaysWhy() =
        runTest {
            val remote = FakeRemote(mixed)
            val store = store(remote)
            store.ensureLoaded()
            remote.refuse = ApiError.Detail("Not yours", 403)

            assertNull(store.markShownRead())
            store.markRead("n1")
            assertEquals(5, store.state.value.unread)
            assertEquals(
                null,
                store.state.value.rows
                    .first { it.id == "n1" }
                    .readAt,
            )
            assertEquals("Not yours", store.notice.value)
        }

    @Test
    fun aRowReadHereStaysInAnUnreadOnlyListUntilTheNextLoad() =
        runTest {
            val store = store(FakeRemote(mixed))
            store.setUnreadOnly(true)
            store.ensureLoaded()
            store.markRead("n1")
            val shown =
                store.state.value.rows
                    .first { it.id == "n1" }
            assertTrue(shown.readAt != null)
            assertEquals(4, store.state.value.unread)
            store.reload()
            assertFalse(
                store.state.value.rows
                    .any { it.id == "n1" },
            )
        }

    @Test
    fun aLiveArrivalGoesToTheTopOnlyWhenTheFilterWouldShowItAndTheListIsOpen() =
        runTest {
            val remote = FakeRemote(mixed)
            val events = MutableSharedFlow<NotificationEvent>()
            val store = store(remote)
            store.start(events, MutableSharedFlow())
            // The collector must be subscribed before an event is emitted, or the event is dropped unseen.
            runCurrent()
            store.ensureLoaded()
            store.setKind("reports")

            suspend fun arrive(
                row: PaiNotification,
                unread: Int,
            ) {
                events.emit(
                    NotificationEvent.Notification(SseNotificationEvent(row, unread, mapOf("reports" to unread))),
                )
                runCurrent()
            }
            arrive(row("a1", "sessions"), 6)
            assertEquals(
                listOf("n3"),
                store.state.value.rows
                    .map { it.id },
            )
            arrive(row("a2", "reports"), 7)
            assertEquals(
                listOf("a2", "n3"),
                store.state.value.rows
                    .map { it.id },
            )
            arrive(row("a2", "reports"), 7)
            assertEquals(2, store.state.value.rows.size)
            // The counts follow every arrival, hidden or shown.
            assertEquals(7, store.unread.value)

            store.setAttached(false)
            arrive(row("a3", "reports"), 8)
            assertEquals(2, store.state.value.rows.size)
        }

    @Test
    fun aReadElsewhereChangesTheLoadedRowsInPlaceAndRemovesNone() =
        runTest {
            val remote = FakeRemote(mixed)
            val events = MutableSharedFlow<NotificationEvent>()
            val store = store(remote)
            store.start(events, MutableSharedFlow())
            store.setUnreadOnly(true)
            store.ensureLoaded()
            runCurrent()
            assertEquals(
                listOf("n1", "n2", "n3"),
                store.state.value.rows
                    .map { it.id },
            )

            // Another device read n2 and a new row arrived meanwhile.
            remote.rows =
                listOf(row("n0")) +
                remote.rows.map { if (it.id == "n2") it.copy(readAt = "2026-11-20T12:00:00+00:00") else it }
            events.emit(NotificationEvent.Read(5))
            runCurrent()

            val rows = store.state.value.rows
            assertEquals(listOf("n0", "n1", "n2", "n3"), rows.map { it.id })
            assertTrue(rows.first { it.id == "n2" }.readAt != null)
            // The refresh asked without the Unread narrowing, or n2 would have been missing from the answer.
            assertFalse(remote.listCalls.last().unreadOnly)
        }

    @Test
    fun olderPagesAppendWithoutRepeatingARow() =
        runTest {
            val store = store(FakeRemote(mixed), pageSize = 2)
            store.ensureLoaded()
            assertTrue(store.state.value.hasMore)
            store.loadMore()
            store.loadMore()
            assertEquals(
                mixed.map { it.id },
                store.state.value.rows
                    .map { it.id },
            )
            assertFalse(store.state.value.hasMore)
        }

    @Test
    fun withoutTheKindsTheListStillLoadsAsAll() =
        runTest {
            val remote = FakeRemote(mixed).apply { kindsFail = true }
            val store = store(remote, InMemoryFilterMemory(kindId = "reports"))
            store.ensureLoaded()
            assertTrue(store.state.value.loaded)
            assertEquals(listOf<String?>(null), remote.listCalls.map { it.channel })
            // Once the kinds can be read the remembered kind takes effect and its list replaces All.
            remote.kindsFail = false
            store.refreshKinds()
            assertEquals("reports", store.state.value.filter.kindId)
            assertEquals(
                listOf("n3"),
                store.state.value.rows
                    .map { it.id },
            )
        }

    @Test
    fun theHintCountsTheUnreadRowsTheFilterHides() =
        runTest {
            val store = store(FakeRemote(mixed))
            store.ensureLoaded()
            store.setKind("todos")
            assertEquals(1, store.state.value.shownUnread)
            assertEquals(4, store.state.value.hiddenUnread)
        }
}
