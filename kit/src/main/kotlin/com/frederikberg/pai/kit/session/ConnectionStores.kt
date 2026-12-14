package com.frederikberg.pai.kit.session

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Holds what a screen area keeps for as long as one sign-in lasts: its stores, so leaving a list for
 * the reader and coming back finds the same rows, and a rotation does not read everything again. A
 * different connection, or signing out, cancels everything the previous one started.
 */
class ConnectionStores(
    private val parent: CoroutineScope,
    state: StateFlow<SessionState>,
    /**
     * Runs when the session ends, after its stores are gone. [rejected] is true when the server ended
     * it (a credential that lapsed, a device taken off the list) and false when the person signed out.
     */
    private val onSignedOut: suspend (rejected: Boolean) -> Unit = {},
) {
    private var owner: Connection? = null
    private var scope: CoroutineScope? = null
    private val stores = HashMap<Any, Any>()

    init {
        // The baseline is taken here, not when the collector first runs: a state that is conflated away before
        // the collector starts, or between two of its turns, must still read as a change from this one.
        var previous: SessionState = state.value
        parent.launch {
            state.collect { current ->
                // Each end of a session is its own SignedOut instance, so one that was reached through a
                // sign-in the collector never saw still differs from the one before it.
                if (current === previous) return@collect
                val before = (previous as? SessionState.SignedIn)?.connection
                previous = current
                if (current is SessionState.SignedIn) {
                    if (current.connection !== before) release()
                } else {
                    release()
                    onSignedOut((current as SessionState.SignedOut).rejection != null)
                }
            }
        }
    }

    /** The store for [key] under [connection], built by [create] on first use with a scope that ends when the connection does. */
    @Synchronized
    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(
        connection: Connection,
        key: Any,
        create: (CoroutineScope) -> T,
    ): T {
        if (owner !== connection) {
            release()
            owner = connection
        }
        val storeScope =
            scope
                ?: CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job])).also {
                    scope =
                        it
                }
        return stores.getOrPut(key) { create(storeScope) } as T
    }

    @Synchronized
    private fun release() {
        scope?.cancel()
        scope = null
        owner = null
        stores.clear()
    }
}
