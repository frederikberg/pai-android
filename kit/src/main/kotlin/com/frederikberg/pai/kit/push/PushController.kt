package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.api.ensureVapidKey
import com.frederikberg.pai.kit.api.getVapidKey
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Notifications through a helper app (a UnifiedPush distributor): turning them on asks the server for
 * its VAPID key and the helper app for an endpoint, the endpoint goes to the server as a subscription,
 * and the server then pushes to the helper app as it pushes to a browser. It lives as long as the app,
 * because a helper app delivers an endpoint to a process that may have just started with no screen.
 *
 * Choosing among several helper apps needs a screen, so this path registers only when the person turns
 * notifications on; once registered, every start re-asserts the registration.
 */
class PushController(
    private val registrar: PushRegistrar,
    private val platform: PushPlatform,
    session: () -> PushSession?,
    optOut: PushOptOut,
    /** How the helper app and the server's subscription list name this phone. */
    private val label: String,
    private val registrationTimeoutMs: Long = REGISTRATION_TIMEOUT_MS,
) : SubscriptionPushControl(session, optOut) {
    override val backend = PushBackend.UnifiedPush

    override val subscriptionId: String? get() = registrar.record()?.subscriptionId

    /** Whether a push that arrives belongs to a registration this phone still holds. */
    fun receives(): Boolean = registrar.record() != null

    /**
     * Works out where things stand and re-asserts a registration that exists: the helper app hands its
     * endpoint over again and the server is told once more, which catches an endpoint that changed
     * while the app was closed.
     */
    override suspend fun refresh() {
        val current = session() ?: return
        try {
            val subscription = registrar.current(current.api, current.serverUrl)
            when {
                !platform.hasDistributor() -> mutableStatus.value = PushStatus.NoDistributor
                subscription != null -> {
                    registered(subscription)
                    current.api.getVapidKey()?.let { platform.register(it, label) }
                }
                else -> mutableStatus.value = PushStatus.Off
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            mutableStatus.value = PushStatus.LoadFailed(e.userMessage)
        }
    }

    /** The person turned notifications on, with a helper app already chosen. */
    override suspend fun enable() {
        val current = session() ?: return
        optOut.turnedOff = false
        if (!platform.hasDistributor()) {
            mutableStatus.value = PushStatus.NoDistributor
            return
        }
        mutableStatus.value = PushStatus.Registering
        try {
            platform.register(current.api.ensureVapidKey(), label)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            mutableStatus.value = PushStatus.Failed(e.userMessage)
            return
        }
        // A helper app that never answers would leave the section on "Setting up" for good.
        withTimeoutOrNull(registrationTimeoutMs) { status.first { it != PushStatus.Registering } }
        mutableStatus.update {
            if (it ==
                PushStatus.Registering
            ) {
                PushStatus.Failed(REGISTRATION_TIMEOUT_MESSAGE)
            } else {
                it
            }
        }
    }

    /** The helper app's answer to a registration: hand the endpoint to the server. Ignored while signed out. */
    suspend fun onNewEndpoint(endpoint: PushEndpointInfo) {
        val current = session() ?: return
        try {
            registered(registrar.register(current.api, current.serverUrl, endpoint, label))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            mutableStatus.value = PushStatus.Failed(e.userMessage)
        }
    }

    fun onRegistrationFailed(reason: String) {
        mutableStatus.value = PushStatus.Failed(reason)
    }

    /** The helper app dropped this app: the server's copy is useless, so it goes too. */
    suspend fun onUnregistered() {
        registrar.unregister(session()?.api)
        mutableStatus.update { if (it is PushStatus.Registered || it == PushStatus.Registering) PushStatus.Off else it }
    }

    override suspend fun disable() {
        optOut.turnedOff = true
        platform.unregister()
        registrar.unregister(session()?.api)
        mutableStatus.value = PushStatus.Off
    }

    override fun onSignedOut() {
        platform.unregister()
        registrar.forget()
        forgetShown()
    }

    companion object {
        const val REGISTRATION_TIMEOUT_MS = 30_000L
        const val REGISTRATION_TIMEOUT_MESSAGE = "The helper app did not answer. Open it once, then try again."
    }
}
