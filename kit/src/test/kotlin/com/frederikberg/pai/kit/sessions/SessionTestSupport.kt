package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.CloseResponse
import com.frederikberg.pai.contract.CloseStatus
import com.frederikberg.pai.contract.DeleteResponse
import com.frederikberg.pai.contract.DeleteStatus
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.ResumeResponse
import com.frederikberg.pai.contract.ResumeStatus
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.kit.api.SessionSearchHit
import com.frederikberg.pai.kit.api.SessionSearchMode
import com.frederikberg.pai.kit.api.SessionSearchPage
import com.frederikberg.pai.kit.api.SessionsPage
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** A session as the list payload carries it; [updated] is the stamp the incremental sync compares. */
fun session(
    id: String,
    title: String? = id,
    activity: String = "2026-11-20T09:00:00+00:00",
    updated: String = activity,
    display: DisplayState? = DisplayState.Done,
    state: SessionState? = SessionState.Ready,
    kind: SessionKind? = SessionKind.Conversation,
    pinnedAt: String? = null,
    taskId: String? = null,
    noMemory: Boolean = false,
    imagesAsText: Boolean = false,
    status: SessionStatus = SessionStatus.Active,
) = Session(
    id = id,
    sessionType = "home",
    status = status,
    title = title,
    lastActivityAt = activity,
    updatedAt = updated,
    displayState = display,
    state = state,
    kind = kind,
    pinnedAt = pinnedAt,
    taskId = taskId,
    noMemory = noMemory,
    imagesAsText = imagesAsText,
)

/** A server that answers from what the test put in it and records what it was asked. */
class FakeSessionsRemote : SessionsRemote {
    var first: suspend (Int, TimeBounds?) -> SessionsPage = { _, _ -> SessionsPage(emptyList(), null) }
    var next: suspend (String, Int, TimeBounds?) -> SessionsPage = { _, _, _ -> SessionsPage(emptyList(), null) }
    var changed: suspend (String, Int) -> List<Session> = { _, _ -> emptyList() }
    var onSearch: suspend (String, SessionSearchMode, TimeBounds?) -> SessionSearchPage =
        { _, _, _ -> SessionSearchPage(emptyList(), false) }
    var byId: suspend (String) -> Session? = { null }
    var onPin: suspend (String, Boolean) -> Session =
        { id, pin -> session(id, pinnedAt = if (pin) "2026-11-21T00:00:00+00:00" else null) }
    var renamed: suspend (String, String) -> Session = { id, title -> session(id, title = title) }
    var onLock: suspend (String, Boolean) -> Session = { id, _ -> session(id) }
    var onImagesAsText: suspend (String, Boolean) -> Session = { id, on -> session(id, imagesAsText = on) }
    var onIdle: suspend (String, Int?) -> Session = { id, _ -> session(id) }
    var closed: suspend (String) -> CloseResponse = { CloseResponse(CloseStatus.Closed) }
    var compacted: suspend (String) -> String = { "started" }
    var resumed: suspend (String) -> ResumeResponse = { ResumeResponse(ResumeStatus.Resumed) }
    var deleted: suspend (String) -> DeleteResponse = { DeleteResponse(DeleteStatus.Deleted) }

    val sync = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    val status = MutableSharedFlow<SessionStatusUpdate>(extraBufferCapacity = 8)

    val calls = mutableListOf<String>()

    override suspend fun firstPage(
        limit: Int,
        window: TimeBounds?,
    ) = first(limit, window).also { calls += "first" }

    override suspend fun nextPage(
        cursor: String,
        limit: Int,
        window: TimeBounds?,
    ) = next(cursor, limit, window).also { calls += "next:$cursor" }

    override suspend fun changedSince(
        since: String,
        limit: Int,
    ) = changed(since, limit).also { calls += "since:$since" }

    override suspend fun search(
        text: String,
        mode: SessionSearchMode,
        limit: Int,
        window: TimeBounds?,
    ) = run {
        calls += "search:${mode.wire}:$text"
        onSearch(text, mode, window)
    }

    override suspend fun byId(id: String) = byId.invoke(id).also { calls += "byId:$id" }

    override suspend fun setPinned(
        id: String,
        pinned: Boolean,
    ) = onPin(id, pinned).also { calls += "pin:$id:$pinned" }

    var setHiddenAnswer: suspend (String, Boolean) -> Session =
        { id, hidden -> session(id).copy(hiddenAt = if (hidden) "2026-11-21T00:00:00+00:00" else null) }

    override suspend fun setHidden(
        id: String,
        hidden: Boolean,
    ) = setHiddenAnswer(id, hidden).also { calls += "hide:$id:$hidden" }

    override suspend fun rename(
        id: String,
        title: String,
    ) = renamed(id, title).also { calls += "rename:$id:$title" }

    override suspend fun setTitleLocked(
        id: String,
        locked: Boolean,
    ) = onLock(id, locked).also { calls += "lock:$id:$locked" }

    override suspend fun setImagesAsText(
        id: String,
        on: Boolean,
    ) = onImagesAsText(id, on).also { calls += "imagesAsText:$id:$on" }

    override suspend fun setIdleTimeout(
        id: String,
        minutes: Int?,
    ) = onIdle(id, minutes).also { calls += "idle:$id:$minutes" }

    override suspend fun close(id: String) = closed(id).also { calls += "close:$id" }

    override suspend fun compactAndClose(id: String) = compacted(id).also { calls += "compact:$id" }

    override suspend fun resume(id: String) = resumed(id).also { calls += "resume:$id" }

    override suspend fun delete(id: String) = deleted(id).also { calls += "delete:$id" }

    override fun syncRequests(): Flow<Unit> = sync

    override fun statusUpdates(): Flow<SessionStatusUpdate> = status
}

fun hit(
    session: Session,
    tier: Int? = null,
) = SessionSearchHit(
    session,
    com.frederikberg.pai.contract
        .SessionSearchRanking(score = 0.5, tier = tier),
)

fun refused(
    status: Int,
    detail: String,
): ApiError = ApiError.Detail(detail, status)
