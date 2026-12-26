package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.CloseResponse
import com.frederikberg.pai.contract.DeleteResponse
import com.frederikberg.pai.contract.ResumeResponse
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.SessionSearchMode
import com.frederikberg.pai.kit.api.SessionSearchPage
import com.frederikberg.pai.kit.api.SessionsPage
import com.frederikberg.pai.kit.api.closeSession
import com.frederikberg.pai.kit.api.compactAndCloseSession
import com.frederikberg.pai.kit.api.deleteSession
import com.frederikberg.pai.kit.api.listSessions
import com.frederikberg.pai.kit.api.renameSession
import com.frederikberg.pai.kit.api.resumeSession
import com.frederikberg.pai.kit.api.searchSessions
import com.frederikberg.pai.kit.api.sessionsChangedSince
import com.frederikberg.pai.kit.api.setSessionHidden
import com.frederikberg.pai.kit.api.setSessionIdleTimeout
import com.frederikberg.pai.kit.api.setSessionImagesAsText
import com.frederikberg.pai.kit.api.setSessionPinned
import com.frederikberg.pai.kit.api.setSessionTitleLocked
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.live.SessionEvent
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge

/** A status the open session's stream pushed. */
class SessionStatusUpdate(
    val sessionId: String,
    val status: SseStatusEvent,
)

/** Everything the session list reads from or tells the server; tests stand a fake in its place. */
interface SessionsRemote {
    suspend fun firstPage(
        limit: Int,
        window: TimeBounds? = null,
    ): SessionsPage

    suspend fun nextPage(
        cursor: String,
        limit: Int,
        window: TimeBounds? = null,
    ): SessionsPage

    suspend fun changedSince(
        since: String,
        limit: Int,
    ): List<Session>

    suspend fun search(
        text: String,
        mode: SessionSearchMode,
        limit: Int,
        window: TimeBounds?,
    ): SessionSearchPage

    /** One session by id, wherever it sits in the list; null when the server has none the caller may see. */
    suspend fun byId(id: String): Session?

    suspend fun setPinned(
        id: String,
        pinned: Boolean,
    ): Session

    suspend fun setHidden(
        id: String,
        hidden: Boolean,
    ): Session

    suspend fun rename(
        id: String,
        title: String,
    ): Session

    suspend fun setTitleLocked(
        id: String,
        locked: Boolean,
    ): Session

    suspend fun setImagesAsText(
        id: String,
        on: Boolean,
    ): Session

    suspend fun setIdleTimeout(
        id: String,
        minutes: Int?,
    ): Session

    suspend fun close(id: String): CloseResponse

    /** The server's `status`: `started`, or `already_running` when a run for the session is in flight. */
    suspend fun compactAndClose(id: String): String

    suspend fun resume(id: String): ResumeResponse

    suspend fun delete(id: String): DeleteResponse

    /** Emits whenever the list should be synced: the server said it changed, or the stream came back and may have missed something. */
    fun syncRequests(): Flow<Unit>

    /** The `status` events of whichever session is open, for the dot and the counts of its row. */
    fun statusUpdates(): Flow<SessionStatusUpdate>
}

class ApiSessionsRemote(
    private val connection: Connection,
) : SessionsRemote {
    private val api get() = connection.api

    override suspend fun firstPage(
        limit: Int,
        window: TimeBounds?,
    ) = api.listSessions(limit = limit, activeSince = window?.sinceWire, activeUntil = window?.untilWire)

    override suspend fun nextPage(
        cursor: String,
        limit: Int,
        window: TimeBounds?,
    ) = api.listSessions(
        cursor = cursor,
        limit = limit,
        activeSince = window?.sinceWire,
        activeUntil = window?.untilWire,
    )

    override suspend fun changedSince(
        since: String,
        limit: Int,
    ) = api.sessionsChangedSince(since, limit)

    override suspend fun search(
        text: String,
        mode: SessionSearchMode,
        limit: Int,
        window: TimeBounds?,
    ) = api.searchSessions(text, mode, limit, window?.sinceWire, window?.untilWire)

    /** There is no by-id route; `q` matches a substring of the id too, so a whole id finds exactly its session. */
    override suspend fun byId(id: String): Session? =
        api.listSessions(limit = 1, kind = null, query = id).sessions.firstOrNull { it.id == id }

    override suspend fun setPinned(
        id: String,
        pinned: Boolean,
    ) = api.setSessionPinned(id, pinned)

    override suspend fun setHidden(
        id: String,
        hidden: Boolean,
    ) = api.setSessionHidden(id, hidden)

    override suspend fun rename(
        id: String,
        title: String,
    ) = api.renameSession(id, title)

    override suspend fun setTitleLocked(
        id: String,
        locked: Boolean,
    ) = api.setSessionTitleLocked(id, locked)

    override suspend fun setImagesAsText(
        id: String,
        on: Boolean,
    ) = api.setSessionImagesAsText(id, on)

    override suspend fun setIdleTimeout(
        id: String,
        minutes: Int?,
    ) = api.setSessionIdleTimeout(id, minutes)

    override suspend fun close(id: String) = api.closeSession(id)

    override suspend fun compactAndClose(id: String) = api.compactAndCloseSession(id)

    override suspend fun resume(id: String) = api.resumeSession(id)

    override suspend fun delete(id: String) = api.deleteSession(id)

    override fun syncRequests(): Flow<Unit> =
        merge(
            connection.streams.notifications.events
                .filter { it is NotificationEvent.SessionsChanged }
                .map { },
            connection.healSignals(),
        )

    override fun statusUpdates(): Flow<SessionStatusUpdate> =
        connection.sessionEvents.events.mapNotNull { bus ->
            (bus.event as? SessionEvent.Status)?.let { SessionStatusUpdate(bus.sessionId, it.status) }
        }
}
