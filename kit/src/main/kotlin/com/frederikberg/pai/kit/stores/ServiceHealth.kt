package com.frederikberg.pai.kit.stores

import com.frederikberg.pai.kit.api.getClaudeAuth
import com.frederikberg.pai.kit.composer.NewSessionStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether the assistant can answer at all: the account it runs on is signed out, or its sign-in is refused. */
class ServiceHealth(
    private val api: ApiClient,
) {
    private val _signedOut = MutableStateFlow(false)
    val signedOut: StateFlow<Boolean> = _signedOut.asStateFlow()

    /** A failed read keeps the last answer. */
    suspend fun load() {
        try {
            _signedOut.value = NewSessionStore.claudeUnavailable(api.getClaudeAuth())
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            return
        }
    }
}
