package com.frederikberg.pai.sessions

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionActionRules
import com.frederikberg.pai.kit.sessions.SessionRows
import kotlinx.coroutines.launch

/** What a press on a session does, the same from the list and from its sheet: the action and what is said after it. */
class SessionActions(
    private val graph: AppGraph,
    connection: Connection,
) {
    private val store = graph.sessionList(connection)
    private val words = graph.appContext

    fun togglePin(session: Session) {
        val pinning = session.pinnedAt == null
        val taken = store.togglePinned(session.id)
        graph.appScope.launch {
            if (taken.await()) {
                graph.notices.show(
                    words.getString(
                        if (pinning) R.string.sessions_notice_pinned else R.string.sessions_notice_unpinned,
                    ),
                    words.getString(R.string.sessions_notice_undo),
                ) { store.togglePinned(session.id) }
            }
        }
    }

    /**
     * Takes the session out of the list, or puts it back, and says which with the way to undo it; undoing a hide
     * pins again what was pinned, since hiding unpins.
     */
    fun toggleHidden(session: Session) {
        val hiding = session.hiddenAt == null
        val wasPinned = session.pinnedAt != null
        val taken = store.setHidden(session.id, hiding)
        graph.appScope.launch {
            if (!taken.await()) return@launch
            graph.notices.show(
                words.getString(if (hiding) R.string.sessions_notice_hidden else R.string.sessions_notice_unhidden),
                words.getString(R.string.sessions_notice_undo),
            ) {
                graph.appScope.launch {
                    if (store.setHidden(session.id, !hiding).await() &&
                        hiding &&
                        wasPinned
                    ) {
                        store.togglePinned(session.id)
                    }
                }
            }
        }
    }

    /** Closes a session that can be opened again, with that offered as the undo; see [closeNeedsYes]. */
    fun close(session: Session) {
        val closed = store.close(session.id)
        graph.appScope.launch {
            if (!closed.await() || !reopens(session)) return@launch
            graph.notices.show(
                words.getString(R.string.sessions_notice_closed),
                words.getString(R.string.sessions_notice_undo),
            ) { store.resume(session.id) }
        }
    }

    /** A close that cannot be taken back asks first. */
    fun closeNeedsYes(session: Session): Boolean = SessionActionRules.closeDeletes(session) || !reopens(session)

    private fun reopens(session: Session) = SessionActionRules.canResume(SessionRows.closed(session))

    fun resume(session: Session) = store.resume(session.id)

    fun compactAndClose(session: Session) = store.compactAndClose(session.id)

    fun delete(session: Session) = store.delete(session.id)

    fun setImagesAsText(
        session: Session,
        on: Boolean,
    ) = store.setImagesAsText(session.id, on)

    fun setIdleTimeout(
        session: Session,
        minutes: Int?,
    ) = store.setIdleTimeout(session.id, minutes)

    /** Saves a name, or hands naming back to the server; null when done, else what to show beside the field. */
    suspend fun rename(
        session: Session,
        title: String,
        automatic: Boolean,
    ): String? = store.saveRename(session.id, title, automatic)
}
