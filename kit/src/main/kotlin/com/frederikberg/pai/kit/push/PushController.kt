package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.api.ensureVapidKey
import com.frederikberg.pai.kit.api.getVapidKey
import com.frederikberg.pai.kit.api.sendTestPush
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicReference

/** What the phone's side of push is doing, for the section that explains and controls it. */
sealed interface PushStatus {
    data object Loading : PushStatus

    /** The server could not be asked at all. */
    data class LoadFailed(
        val message: String,
    ) : PushStatus

    /** No distributor app is installed: the one thing the person has to do first. */
    data object NoDistributor : PushStatus

    data object Off : PushStatus

    /** Asked the distributor for an endpoint; its answer arrives through [PushController.onNewEndpoint]. */
    data object Registering : PushStatus

    data object Registered : PushStatus

    data class Failed(
        val message: String,
    ) : PushStatus
}

/** What a test push came to, for the line the section shows. */
sealed interface PushNotice {
    /** The server handed the test to at least one device. */
    data object TestSent : PushNotice

    /** The server had nobody to deliver the test to, or none accepted it. */
    data object TestNotDelivered : PushNotice

    data class Error(
        val message: String,
    ) : PushNotice
}

/** The connection a controller works through while someone is signed in. */
class PushSession(
    val api: ApiClient,
    val serverUrl: String,
)

/**
 * The state machine behind notifications: turning them on asks the server for its VAPID key and the
 * distributor for an endpoint, the endpoint goes to the server as a subscription, and the server then
 * pushes to the distributor. It lives as long as the app, because a distributor delivers an endpoint to
 * a process that may have just started with no screen open.
 */
class PushController(
    private val registrar: PushRegistrar,
    private val platform: PushPlatform,
    private val session: () -> PushSession?,
    /** How the distributor and the server's subscription list name this phone. */
    private val label: String,
    private val registrationTimeoutMs: Long = REGISTRATION_TIMEOUT_MS,
) {
    private val _status = MutableStateFlow<PushStatus>(PushStatus.Loading)
    val status: StateFlow<PushStatus> = _status.asStateFlow()

    private val _notice = MutableStateFlow<PushNotice?>(null)
    val notice: StateFlow<PushNotice?> = _notice.asStateFlow()

    /** The subscription a sign-out forgot here and the clean-up has yet to delete on the server. */
    private val leaving = AtomicReference<String?>(null)

    fun clearNotice() {
        _notice.value = null
    }

    /**
     * Works out where things stand and re-asserts a registration that exists: the distributor hands its
     * endpoint over again and the server is told once more, which ties the subscription to this sign-in
     * and catches an endpoint that changed while the app was closed.
     */
    suspend fun refresh() {
        val current = session() ?: return
        try {
            val registered = registrar.isRegistered(current.api, current.serverUrl)
            _status.value =
                when {
                    !platform.hasDistributor() -> PushStatus.NoDistributor
                    registered -> PushStatus.Registered
                    else -> PushStatus.Off
                }
            if (registered && platform.hasDistributor()) {
                current.api.getVapidKey()?.let { platform.register(it, label) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _status.value = PushStatus.LoadFailed(e.userMessage)
        }
    }

    /** The person turned notifications on, with a distributor already chosen. */
    suspend fun enable() {
        val current = session() ?: return
        if (!platform.hasDistributor()) {
            _status.value = PushStatus.NoDistributor
            return
        }
        _status.value = PushStatus.Registering
        try {
            platform.register(current.api.ensureVapidKey(), label)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _status.value = PushStatus.Failed(e.userMessage)
            return
        }
        // A distributor that never answers would leave the section on "Setting up" for good.
        withTimeoutOrNull(registrationTimeoutMs) { _status.first { it != PushStatus.Registering } }
        _status.update { if (it == PushStatus.Registering) PushStatus.Failed(REGISTRATION_TIMEOUT_MESSAGE) else it }
    }

    /** The distributor's answer to a registration: hand the endpoint to the server. Ignored while signed out. */
    suspend fun onNewEndpoint(endpoint: PushEndpointInfo) {
        val current = session() ?: return
        try {
            registrar.register(current.api, current.serverUrl, endpoint, label)
            _status.value = PushStatus.Registered
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _status.value = PushStatus.Failed(e.userMessage)
        }
    }

    fun onRegistrationFailed(reason: String) {
        _status.value = PushStatus.Failed(reason)
    }

    /** The distributor dropped this app: the server's copy is useless, so it goes too. */
    suspend fun onUnregistered() {
        registrar.unregister(session()?.api)
        _status.update { if (it == PushStatus.Registered || it == PushStatus.Registering) PushStatus.Off else it }
    }

    suspend fun disable() {
        platform.unregister()
        registrar.unregister(session()?.api)
        _status.value = PushStatus.Off
    }

    suspend fun sendTest() {
        val current = session() ?: return
        _notice.value =
            try {
                val result = current.api.sendTestPush()
                if (result.delivered > 0) PushNotice.TestSent else PushNotice.TestNotDelivered
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                PushNotice.Error(e.userMessage)
            }
    }

    /**
     * Deletes this phone's own subscription on the server, the clean-up a sign-out runs while the
     * credential still works. Exactly the id this phone was given, whether [onSignedOut] has already
     * made the phone forget it or not.
     */
    suspend fun removeOwnSubscription(api: ApiClient) {
        val id = leaving.getAndSet(null) ?: registrar.record()?.subscriptionId ?: return
        registrar.deleteQuietly(api, id)
    }

    /** Signed out, by the person or by the server: the phone stops listening and forgets its subscription. */
    fun onSignedOut() {
        registrar.record()?.let { leaving.set(it.subscriptionId) }
        platform.unregister()
        registrar.forget()
        _status.value = PushStatus.Loading
        _notice.value = null
    }

    companion object {
        const val REGISTRATION_TIMEOUT_MS = 30_000L
        const val REGISTRATION_TIMEOUT_MESSAGE = "The helper app did not answer. Open it once, then try again."
    }
}
