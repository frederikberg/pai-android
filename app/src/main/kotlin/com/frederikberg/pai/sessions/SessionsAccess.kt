package com.frederikberg.pai.sessions

import android.content.SharedPreferences
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.ApiSessionsRemote
import com.frederikberg.pai.kit.sessions.DiskSessionListCache
import com.frederikberg.pai.kit.sessions.SessionDirectory
import com.frederikberg.pai.kit.sessions.SessionListScope
import com.frederikberg.pai.kit.sessions.SessionListSettings
import com.frederikberg.pai.kit.sessions.SessionListStore
import com.frederikberg.pai.kit.sessions.SessionSearchStore

/** The session list of [connection], read once and kept for as long as the sign-in lasts; its first page is cached across launches. */
fun AppGraph.sessionList(connection: Connection): SessionListStore =
    connectionStores.get(connection, SessionListStore::class) { scope ->
        SessionListStore(
            remote = ApiSessionsRemote(connection),
            scope = scope,
            settings = PreferencesSessionListSettings(prefs(SESSIONS_AREA)),
            cache = DiskSessionListCache(cacheStore(connection, SESSIONS_AREA)),
        ).also { it.start() }
    }

/** The session search of [connection]; its results feed the list's directory so an opened hit finds its row. */
fun AppGraph.sessionSearch(connection: Connection): SessionSearchStore =
    connectionStores.get(connection, SessionSearchStore::class) { scope ->
        SessionSearchStore(ApiSessionsRemote(connection), scope, sessionList(connection))
    }

/** The session rows of [connection], read by every screen that shows a session: the list's own store. */
fun AppGraph.sessionDirectory(connection: Connection): SessionDirectory = sessionList(connection)

private const val SESSIONS_AREA = "sessions"

/** Scope and "hide closed" survive a restart in the app's own preferences file. */
private class PreferencesSessionListSettings(
    private val preferences: SharedPreferences,
) : SessionListSettings {
    override var scope: SessionListScope
        get() = SessionListScope.of(preferences.getString(SCOPE, null))
        set(value) = preferences.edit().putString(SCOPE, value.wire).apply()

    override var hideClosed: Boolean
        get() = preferences.getBoolean(HIDE_CLOSED, false)
        set(value) = preferences.edit().putBoolean(HIDE_CLOSED, value).apply()

    private companion object {
        const val SCOPE = "scope"
        const val HIDE_CLOSED = "hide_closed"
    }
}
