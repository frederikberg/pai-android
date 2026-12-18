package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.api.getPushRelay
import com.frederikberg.pai.kit.api.listPushSubscriptions
import com.frederikberg.pai.kit.api.registerNativePush
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/**
 * Notifications through Google's push service and the push relay. Registering takes this install's
 * push token to the relay the server names, which answers with a sealed ticket; the ticket and a
 * content key generated here go to the server, which seals every push with that key and posts it to
 * the relay under the ticket. The relay and Google carry bytes only this phone can open.
 *
 * Like the iPhone, the phone registers by itself once the person allows notifications, unless they
 * turned them off here. A registration is kept current without the person: it is made again when the
 * push token changed, when the relay's ticket is about to expire, and when the server no longer lists
 * it (the server drops one whose ticket the relay refuses). Only [disable] and signing out end it.
 */
class NativePushController(
    private val relay: PushRelayClient,
    private val fcm: FcmPlatform,
    private val records: NativePushRecordStore,
    private val helperApp: HelperAppCleanup,
    session: () -> PushSession?,
    optOut: PushOptOut,
    /** Whether the phone lets this app post notifications at all. */
    private val notificationsAllowed: () -> Boolean,
    private val label: String,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
) : SubscriptionPushControl(session, optOut) {
    override val backend = PushBackend.Fcm

    override val subscriptionId: String? get() = records.read()?.subscriptionId

    /**
     * One check or registration at a time. The start of the app, the daily check and a new token can ask at once,
     * and two first registrations would each mint an installation id: the server would keep both rows and the
     * phone, holding only one key, would show the other's every push as unreadable.
     */
    private val registering = Mutex()

    override suspend fun refresh() = registering.withLock { check() }

    private suspend fun check() {
        val current = session() ?: return
        try {
            val moved = helperApp.remove(current.api)
            val record = records.read()?.takeIf { it.serverUrl == current.serverUrl }
            if (record == null) {
                if (moved || (!optOut.turnedOff && notificationsAllowed())) {
                    register(current, null, silent = false)
                } else {
                    mutableStatus.value = PushStatus.Off
                }
                return
            }
            if (current.api.listPushSubscriptions().none { it.id == record.subscriptionId }) {
                register(current, record, silent = false)
                return
            }
            registered(record.subscriptionId)
            val token = fcm.token()
            if (token != null && (token != record.pushToken || record.expiresSoon())) {
                register(current, record, silent = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            mutableStatus.value = PushStatus.LoadFailed(e.userMessage)
        }
    }

    override suspend fun enable() =
        registering.withLock {
            val current = session() ?: return@withLock
            optOut.turnedOff = false
            register(current, records.read()?.takeIf { it.serverUrl == current.serverUrl }, silent = false)
        }

    /** Google's service issued this install a new token: the relay's ticket belongs to the old one. */
    suspend fun onTokenChanged() =
        registering.withLock {
            val current = session() ?: return@withLock
            val record = records.read()?.takeIf { it.serverUrl == current.serverUrl } ?: return@withLock
            register(current, record, silent = true)
        }

    override suspend fun disable() =
        registering.withLock {
            optOut.turnedOff = true
            val record = records.read()
            records.clear()
            val api = session()?.api
            if (record != null && api != null) deleteQuietly(api, record.subscriptionId)
            fcm.forgetToken()
            mutableStatus.value = PushStatus.Off
        }

    override fun onSignedOut() {
        records.clear()
        fcm.forgetToken()
        forgetShown()
    }

    /** What a push that arrived as [type] with [blob] asks the phone to do; nothing while no registration is held. */
    fun receive(
        type: String?,
        blob: String?,
    ): PushReceipt {
        val record = records.read() ?: return PushReceipt.Ignore
        return when (type) {
            // A signal carries nothing; the only one sent is an alarm that stopped.
            TYPE_BACKGROUND -> PushReceipt.RecheckAlarms
            TYPE_ALERT -> {
                val content =
                    try {
                        PushEnvelope.open(blob.orEmpty(), record.contentKeyBytes, record.installationId)
                    } catch (_: PushEnvelopeException) {
                        null
                    }
                PushReceipt.of(content)
            }
            else -> PushReceipt.Ignore
        }
    }

    /**
     * Registers with the relay and then the server. A [silent] registration keeps the section as it is
     * when it fails (the old one still works for now) and leaves the reason as a notice.
     */
    private suspend fun register(
        current: PushSession,
        previous: NativePushRecord?,
        silent: Boolean,
    ) {
        if (!silent) mutableStatus.value = PushStatus.Registering
        try {
            val relayConfig = current.api.getPushRelay()
            val token = fcm.token() ?: throw PushRelayException(NO_TOKEN_MESSAGE)
            val ticket = relay.register(relayConfig.url, relayConfig.app, PLATFORM, token)
            val installationId = previous?.installationId ?: UUID.randomUUID().toString()
            val contentKey = previous?.contentKey ?: newContentKey()
            val created = current.api.registerNativePush(installationId, ticket.ticket, contentKey, label)
            records.write(
                NativePushRecord(current.serverUrl, installationId, contentKey, created.id, token, ticket.expiresAtMs),
            )
            registered(created.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PushRelayException) {
            failed(e.message.orEmpty(), silent)
        } catch (e: ApiError) {
            failed(e.userMessage, silent)
        }
    }

    private fun failed(
        message: String,
        silent: Boolean,
    ) {
        if (silent) {
            mutableNotice.value = PushNotice.Error(message)
        } else {
            mutableStatus.value =
                PushStatus.Failed(message)
        }
    }

    private fun NativePushRecord.expiresSoon() = ticketExpiresAtMs - nowMs() < RENEW_BEFORE_EXPIRY_MS

    private fun newContentKey(): String =
        Base64.getEncoder().encodeToString(ByteArray(PushEnvelope.CONTENT_KEY_BYTES).also(random::nextBytes))

    companion object {
        const val PLATFORM = "fcm"
        const val TYPE_ALERT = "alert"
        const val TYPE_BACKGROUND = "background"
        const val NO_TOKEN_MESSAGE = "Google Play services did not give this phone a push token. Try again later."

        /** A ticket is made again this long before it expires; the relay issues them for about three months. */
        const val RENEW_BEFORE_EXPIRY_MS = 30L * 24 * 60 * 60 * 1000
    }
}
