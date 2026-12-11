package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.kit.api.listSignIns
import com.frederikberg.pai.kit.api.revokeSignIn
import com.frederikberg.pai.kit.api.signOutEverywhere
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The caller's own phones and browsers as listed; [rows] is null until the first read succeeds. */
data class SignInsState(
    val rows: List<SignIn>? = null,
    val error: String? = null,
    val busy: Boolean = false,
) {
    /** Every phone and browser, most recently seen first as the server sends them; machine keys are the owner's concern. */
    val devices: List<SignIn> get() = rows.orEmpty().filter { it.kind != SignInKind.Machine }

    /** Whether anything is still signed in, which is what "sign out everywhere" is worth offering for. */
    val hasActive: Boolean get() = devices.any { it.active }
}

/**
 * The devices signed in as the caller. This phone's own sign-in ([SignIn.current]) has no sign-out
 * here: the Sign out of the settings list ends it properly, on the server too. Every change reads
 * the list again, so the screen shows what the server holds.
 */
class SignInsStore(
    private val api: ApiClient,
) {
    private val _state = MutableStateFlow(SignInsState())
    val state: StateFlow<SignInsState> = _state.asStateFlow()

    suspend fun load() {
        try {
            _state.value = _state.value.copy(rows = api.listSignIns(), error = null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = _state.value.copy(error = e.userMessage)
        }
    }

    /** Signs one other device out; its next request is answered `device_revoked`. */
    suspend fun revoke(row: SignIn) = run { api.revokeSignIn(row.id) }

    /** Signs every phone and browser of the caller out, this phone included. */
    suspend fun signOutEverywhere() = run { api.signOutEverywhere() }

    private suspend fun run(action: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.value = _state.value.copy(busy = true)
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = _state.value.copy(busy = false, error = e.userMessage)
            return
        }
        try {
            load()
        } finally {
            _state.value = _state.value.copy(busy = false)
        }
    }
}
