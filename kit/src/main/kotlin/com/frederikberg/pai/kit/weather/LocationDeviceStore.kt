package com.frederikberg.pai.kit.weather

import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.contract.StoredLocation
import com.frederikberg.pai.kit.api.getLocationSignInId
import com.frederikberg.pai.kit.api.getStoredLocation
import com.frederikberg.pai.kit.api.listSignIns
import com.frederikberg.pai.kit.api.setLocationSignInId
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The calls the Location page makes; [ApiLocationDeviceRemote] is the real one. */
interface LocationDeviceRemote {
    suspend fun signIns(): List<SignIn>

    /** The sign-in picked to report the location; null for none. */
    suspend fun picked(): String?

    suspend fun pick(signInId: String?)

    suspend fun stored(): StoredLocation?
}

class ApiLocationDeviceRemote(
    private val api: ApiClient,
) : LocationDeviceRemote {
    override suspend fun signIns() = api.listSignIns()

    override suspend fun picked() = api.getLocationSignInId()

    override suspend fun pick(signInId: String?) = api.setLocationSignInId(signInId)

    override suspend fun stored() = api.getStoredLocation()
}

/** One of the person's apps that can report their location. */
data class LocationDevice(
    val id: String,
    val label: String,
    val lastSeenAt: String,
    val thisPhone: Boolean,
)

/** What the Location page draws. [error] is a message in words, shown once and then cleared. */
data class LocationDeviceState(
    val devices: List<LocationDevice> = emptyList(),
    /** The sign-in picked to report; null when none is. */
    val pickedId: String? = null,
    val stored: StoredLocation? = null,
    val loaded: Boolean = false,
    val error: String? = null,
) {
    /** Whether this phone is the picked one. */
    val thisPhoneReports: Boolean get() = devices.any { it.thisPhone && it.id == pickedId }
}

/**
 * Which of the person's devices reports their location, the one setting this app writes about
 * location. The server owns the choice; every change is read back. A phone reports only while it is
 * the picked one, and [reportsFromThisPhone] is how the reporter asks.
 */
class LocationDeviceStore(
    private val remote: LocationDeviceRemote,
) {
    private val _state = MutableStateFlow(LocationDeviceState())
    val state: StateFlow<LocationDeviceState> = _state.asStateFlow()
    private val reading = Mutex()

    fun errorShown() = _state.update { it.copy(error = null) }

    suspend fun load() {
        reading.withLock {
            try {
                val signIns = remote.signIns()
                val devices =
                    signIns
                        .filter { it.kind == SignInKind.App && it.active }
                        .map { LocationDevice(it.id, labelOf(it), it.lastSeenAt, it.current) }
                val picked = remote.picked()
                val stored = remote.stored()
                _state.update { it.copy(devices = devices, pickedId = picked, stored = stored, loaded = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loaded = true, error = e.message ?: "Could not load the location settings") }
            }
        }
    }

    /** Picks [signInId] to report, or none; false when the server refused. */
    suspend fun pick(signInId: String?): Boolean {
        val done =
            try {
                remote.pick(signInId)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "That did not work") }
                false
            }
        load()
        return done
    }

    /** Makes this phone the reporting one, or stops it reporting; turning it off leaves another phone's pick alone, as read now. */
    suspend fun useThisPhone(on: Boolean): Boolean {
        load()
        val own = _state.value.devices.firstOrNull { it.thisPhone }
        if (on) {
            if (own == null) {
                _state.update { it.copy(error = "Could not tell which sign-in this phone is") }
                return false
            }
            return pick(own.id)
        }
        return if (_state.value.thisPhoneReports) pick(null) else true
    }

    /** Whether this phone is the picked one right now, read fresh; false while that cannot be told. */
    suspend fun reportsFromThisPhone(): Boolean {
        load()
        return _state.value.thisPhoneReports
    }

    private fun labelOf(signIn: SignIn): String = signIn.name ?: signIn.userAgent ?: "Device"
}
