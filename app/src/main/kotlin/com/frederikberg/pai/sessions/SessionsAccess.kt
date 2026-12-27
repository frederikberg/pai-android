package com.frederikberg.pai.sessions

import android.content.SharedPreferences
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.ApiSessionsRemote
import com.frederikberg.pai.kit.sessions.DiskSessionListCache
import com.frederikberg.pai.kit.sessions.SessionAction
import com.frederikberg.pai.kit.sessions.SessionDirectory
import com.frederikberg.pai.kit.sessions.SessionListEvent
import com.frederikberg.pai.kit.sessions.SessionListScope
import com.frederikberg.pai.kit.sessions.SessionListSettings
import com.frederikberg.pai.kit.sessions.SessionListStore
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.kit.sessions.SessionSearchStore
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The session list of [connection], read once and kept for as long as the sign-in lasts; its first page is cached across launches. */
fun AppGraph.sessionList(connection: Connection): SessionListStore =
    connectionStores.get(connection, SessionListStore::class) { scope ->
        SessionListStore(
            remote = ApiSessionsRemote(connection),
            scope = scope,
            settings = PreferencesSessionListSettings(prefs(SESSIONS_AREA)),
            cache = DiskSessionListCache(cacheStore(connection, SESSIONS_AREA)),
        ).also { store ->
            store.start()
            // One listener for the whole sign-in: a failure is told wherever the person acted from.
            scope.launch { store.events.collect { say(store, it) } }
        }
    }

private fun AppGraph.say(
    store: SessionListStore,
    event: SessionListEvent,
) {
    val context = appContext
    when (event) {
        is SessionListEvent.Failed ->
            notices.show(event.message, context.getString(R.string.sessions_notice_retry)) { retry(store, event) }
        is SessionListEvent.CompactStarted ->
            notices.show(
                context.getString(
                    if (event.alreadyRunning) {
                        R.string.sessions_notice_compacting_already
                    } else {
                        R.string.sessions_notice_compacting
                    },
                ),
            )
    }
}

/** Does again what failed. A change that failed was put back, so asking for it again repeats it. */
private fun retry(
    store: SessionListStore,
    event: SessionListEvent.Failed,
) {
    val row = store.session(event.sessionId).value
    when (event.action) {
        SessionAction.Pin -> store.togglePinned(event.sessionId)
        // A refused change was put back, so doing it again is flipping what the row shows now.
        SessionAction.Hide -> row?.let { store.setHidden(it.id, it.hiddenAt == null) }
        SessionAction.ImagesAsText -> row?.let { store.setImagesAsText(it.id, !it.imagesAsText) }
        // The value asked for is gone with the refused request; the sheet is where it is chosen again.
        SessionAction.IdleTimeout -> Unit
        SessionAction.Close -> store.close(event.sessionId)
        SessionAction.CompactAndClose -> store.compactAndClose(event.sessionId)
        SessionAction.Delete -> store.delete(event.sessionId)
        SessionAction.Resume -> store.resume(event.sessionId)
    }
}

/** The session search of [connection]; its results feed the list's directory so an opened hit finds its row. */
fun AppGraph.sessionSearch(connection: Connection): SessionSearchStore =
    connectionStores.get(connection, SessionSearchStore::class) { scope ->
        SessionSearchStore(ApiSessionsRemote(connection), scope, sessionList(connection))
    }

/** The session rows of [connection], read by every screen that shows a session: the list's own store. */
fun AppGraph.sessionDirectory(connection: Connection): SessionDirectory = sessionList(connection)

private const val SESSIONS_AREA = "sessions"

/** Scope, "hide closed" and "show hidden" survive a restart in the app's own preferences file. */
private class PreferencesSessionListSettings(
    private val preferences: SharedPreferences,
) : SessionListSettings {
    override var scope: SessionListScope
        get() = SessionListScope.of(preferences.getString(SCOPE, null))
        set(value) = preferences.edit().putString(SCOPE, value.wire).apply()

    override var hideClosed: Boolean
        get() = preferences.getBoolean(HIDE_CLOSED, false)
        set(value) = preferences.edit().putBoolean(HIDE_CLOSED, value).apply()

    override var showHidden: Boolean
        get() = preferences.getBoolean(SHOW_HIDDEN, false)
        set(value) = preferences.edit().putBoolean(SHOW_HIDDEN, value).apply()

    private companion object {
        const val SCOPE = "scope"
        const val HIDE_CLOSED = "hide_closed"
        const val SHOW_HIDDEN = "show_hidden"
    }
}

/** Home's line for Sessions: how many wait for the person, else the title of the latest one that is open. */
fun AppGraph.sessionsStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.sessions") { scope ->
        val store = sessionList(connection)
        DerivedStatus(
            scope,
            store.state.map { state ->
                val waiting = SessionRows.waitingCount(state.rows)
                val latest =
                    state.rows
                        .filter {
                            it.displayState != DisplayState.Closed
                        }.maxByOrNull {
                            it.lastActivityAt
                                .orEmpty()
                        }
                when {
                    waiting > 0 -> StatusLine(StatusPart.WaitingForAnswer(waiting))
                    else -> latest?.title?.let { StatusLine(StatusPart.Words(it)) }
                }
            },
            store::refreshNow,
        )
    }
