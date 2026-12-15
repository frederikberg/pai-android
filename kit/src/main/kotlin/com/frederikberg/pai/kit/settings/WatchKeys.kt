package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.WatchKey
import com.frederikberg.pai.contract.WatchKeyCreated
import com.frederikberg.pai.kit.api.createWatchKey
import com.frederikberg.pai.kit.api.listWatchKeys
import com.frederikberg.pai.kit.api.revokeWatchKey
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The person's watch keys; [keys] is null until the first read succeeds. [justCreated] holds a new
 * key's plain text, which the server never serves again, until [WatchKeysStore.acknowledgeCreated].
 */
data class WatchKeysState(
    val keys: List<WatchKey>? = null,
    val justCreated: WatchKeyCreated? = null,
    val error: String? = null,
    val busy: Boolean = false,
)

/** The keys a Garmin watch reaches the person's alarms with: list, create and revoke. */
class WatchKeysStore(
    private val api: ApiClient,
) {
    private val _state = MutableStateFlow(WatchKeysState())
    val state: StateFlow<WatchKeysState> = _state.asStateFlow()

    suspend fun load() {
        try {
            val read = api.listWatchKeys()
            _state.update { it.copy(keys = read, error = null) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.update { it.copy(error = e.userMessage) }
        }
    }

    /** Mints a key named [name] (blank is ignored); the answer is kept for the one-time display. */
    suspend fun create(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        run { api.createWatchKey(trimmed) }
    }

    suspend fun revoke(key: WatchKey) = run { api.revokeWatchKey(key.id) }

    /** Forgets the plain key once it has been copied or dismissed. */
    fun acknowledgeCreated() = _state.update { it.copy(justCreated = null) }

    private suspend fun <T> run(action: suspend () -> T) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        try {
            val result = action()
            if (result is WatchKeyCreated) _state.update { it.copy(justCreated = result) }
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.update { it.copy(error = e.userMessage) }
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }
}
