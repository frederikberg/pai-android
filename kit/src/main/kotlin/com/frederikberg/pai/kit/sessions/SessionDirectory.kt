package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.Session
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The one place a session's row is read from outside the session list: the session screen, the
 * composer and the notification centre see the same row the list shows, kept current by the list's
 * own sync, instead of each fetching its own copy.
 */
interface SessionDirectory {
    /** The session's row as last known; null while it has not been read, or once it is gone. */
    fun session(id: String): StateFlow<Session?>

    /** This phone just sent into the session, so its order and state are about to change. */
    fun noteOwnSend(id: String)

    /** Reads the session from the server now. */
    suspend fun refresh(id: String)
}

/** A directory that holds what it is given, for tests and for screens built before the session list. */
class InMemorySessionDirectory : SessionDirectory {
    private val rows = HashMap<String, MutableStateFlow<Session?>>()
    private val _ownSends = mutableListOf<String>()
    private val _refreshed = mutableListOf<String>()

    /** Every id [noteOwnSend] was called with, oldest first. */
    val ownSends: List<String> get() = synchronized(rows) { _ownSends.toList() }

    /** Every id [refresh] was called with, oldest first. */
    val refreshed: List<String> get() = synchronized(rows) { _refreshed.toList() }

    fun put(session: Session) {
        flowOf(session.id).value = session
    }

    fun remove(id: String) {
        flowOf(id).value = null
    }

    override fun session(id: String): StateFlow<Session?> = flowOf(id).asStateFlow()

    override fun noteOwnSend(id: String) {
        synchronized(rows) { _ownSends += id }
    }

    override suspend fun refresh(id: String) {
        synchronized(rows) { _refreshed += id }
    }

    private fun flowOf(id: String): MutableStateFlow<Session?> =
        synchronized(rows) { rows.getOrPut(id) { MutableStateFlow(null) } }
}
