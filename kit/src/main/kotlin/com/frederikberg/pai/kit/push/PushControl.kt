package com.frederikberg.pai.kit.push

import com.frederikberg.pai.contract.PushDevice
import com.frederikberg.pai.contract.PushDeviceKind
import com.frederikberg.pai.contract.PushDevicePatch
import com.frederikberg.pai.kit.api.deletePushSubscription
import com.frederikberg.pai.kit.api.listPushDevices
import com.frederikberg.pai.kit.api.sendTestPush
import com.frederikberg.pai.kit.api.updatePushDevice
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Which way notifications reach this phone. */
enum class PushBackend {
    /** Google's push service, through the push relay. */
    Fcm,

    /** A helper app (a UnifiedPush distributor) the person installed. */
    UnifiedPush,
}

/**
 * Which backend a phone uses, decided once at start: Google's when the build carries its project
 * configuration and Google Play services answer, the helper-app path otherwise. A phone with neither a
 * helper app nor Google gets live updates while the app is open.
 */
object PushBackendChoice {
    fun decide(
        firebaseConfigured: Boolean,
        playServicesAvailable: Boolean,
    ): PushBackend = if (firebaseConfigured && playServicesAvailable) PushBackend.Fcm else PushBackend.UnifiedPush
}

/** What the phone's side of push is doing, for the section that explains and controls it. */
sealed interface PushStatus {
    data object Loading : PushStatus

    /** The server could not be asked at all. */
    data class LoadFailed(
        val message: String,
    ) : PushStatus

    /** No helper app is installed: the one thing the person has to do first. Only on the helper-app path. */
    data object NoDistributor : PushStatus

    data object Off : PushStatus

    /** Asked the helper app or the relay for a registration; its answer is on its way. */
    data object Registering : PushStatus

    /** The server holds this phone's subscription under [subscriptionId]. */
    data class Registered(
        val subscriptionId: String,
    ) : PushStatus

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

/** Whether the person turned notifications off on this phone; kept across restarts, forgotten at sign-out. */
interface PushOptOut {
    var turnedOff: Boolean
}

class InMemoryPushOptOut(
    override var turnedOff: Boolean = false,
) : PushOptOut

/**
 * What the notification screens ask of whichever backend this phone uses. Everything here works on
 * this phone's own subscription; the server's list of the person's other devices is the settings'.
 */
interface PushControl {
    val backend: PushBackend

    val status: StateFlow<PushStatus>

    /** The outcome of the last test push or tick change; null when there is nothing to say. */
    val notice: StateFlow<PushNotice?>

    /**
     * This phone as the server lists it among the person's devices: its pause and the kinds it unticked
     * ([PushDevice.mutedChannels]). Null until [loadDevice] found it, and while nothing is registered.
     */
    val device: StateFlow<PushDevice?>

    /** The server-side id of this phone's subscription, which is also its device id; null while there is none. */
    val subscriptionId: String?

    /** Works out where things stand and keeps a registration that exists current. */
    suspend fun refresh()

    /** The person turned notifications on: register, and keep registering on later starts. */
    suspend fun enable()

    /** The person turned notifications off: the server's subscription goes, and stays gone. */
    suspend fun disable()

    /** Reads this phone's entry from the server's device list into [device]. */
    suspend fun loadDevice()

    /** Ticks a notification kind (a `NotificationKindInfo.id`) on or off for this phone; shown at once, put back on a refusal. */
    suspend fun setMuted(
        kind: String,
        muted: Boolean,
    )

    suspend fun sendTest()

    fun clearNotice()

    /**
     * What removes this phone's subscription from the server, to run while the sign-in still works. The
     * id is captured now, so it can run after [onSignedOut] has made the phone forget it.
     */
    fun ownSubscriptionRemoval(): suspend (ApiClient) -> Unit

    /** Signed out, by the person or by the server: the phone stops listening and forgets its subscription. */
    fun onSignedOut()
}

/** What both backends share: the state they publish, and what is done to a subscription that has an id. */
abstract class SubscriptionPushControl(
    protected val session: () -> PushSession?,
    protected val optOut: PushOptOut,
) : PushControl {
    protected val mutableStatus = MutableStateFlow<PushStatus>(PushStatus.Loading)
    override val status: StateFlow<PushStatus> = mutableStatus.asStateFlow()

    protected val mutableNotice = MutableStateFlow<PushNotice?>(null)
    override val notice: StateFlow<PushNotice?> = mutableNotice.asStateFlow()

    private val mutableDevice = MutableStateFlow<PushDevice?>(null)
    override val device: StateFlow<PushDevice?> = mutableDevice.asStateFlow()

    /** Tick changes go out one at a time, in the order they were made. */
    private val tickWrites = Mutex()

    override fun clearNotice() {
        mutableNotice.value = null
    }

    override fun ownSubscriptionRemoval(): suspend (ApiClient) -> Unit {
        val id = subscriptionId ?: return {}
        return { api -> deleteQuietly(api, id) }
    }

    override suspend fun loadDevice() {
        val current = session() ?: return
        val id = subscriptionId
        if (id == null) {
            mutableDevice.value = null
            return
        }
        try {
            mutableDevice.value =
                current.api.listPushDevices().firstOrNull { it.id == id && it.kind == PushDeviceKind.Android }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            mutableNotice.value = PushNotice.Error(e.userMessage)
        }
    }

    override suspend fun setMuted(
        kind: String,
        muted: Boolean,
    ) {
        val current = session() ?: return
        tickWrites.withLock {
            val before = mutableDevice.value ?: return
            val channels = if (muted) (before.mutedChannels + kind).distinct() else before.mutedChannels - kind
            mutableDevice.value = before.copy(mutedChannels = channels)
            try {
                current.api.updatePushDevice(before.id, PushDevicePatch(mutedChannels = channels))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                mutableDevice.value = before
                mutableNotice.value = PushNotice.Error(e.userMessage)
            }
        }
    }

    override suspend fun sendTest() {
        val current = session() ?: return
        mutableNotice.value =
            try {
                val result = current.api.sendTestPush()
                if (result.delivered > 0) PushNotice.TestSent else PushNotice.TestNotDelivered
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                // The server answers 503 when nothing of the person's is subscribed at all.
                if (e.statusCode ==
                    SERVICE_UNAVAILABLE
                ) {
                    PushNotice.TestNotDelivered
                } else {
                    PushNotice.Error(e.userMessage)
                }
            }
    }

    /** Clears what the controller shows; the backend's own forgetting is the subclass's. */
    protected fun forgetShown() {
        mutableStatus.value = PushStatus.Loading
        mutableNotice.value = null
        mutableDevice.value = null
        optOut.turnedOff = false
    }

    protected fun registered(subscriptionId: String) {
        mutableStatus.value = PushStatus.Registered(subscriptionId)
        if (mutableDevice.value?.id != subscriptionId) mutableDevice.value = null
    }

    protected suspend fun deleteQuietly(
        api: ApiClient,
        id: String,
    ) {
        try {
            api.deletePushSubscription(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            // The server drops a subscription that stops answering, and every subscription of a sign-in that ends.
        }
    }

    private companion object {
        const val SERVICE_UNAVAILABLE = 503
    }
}
