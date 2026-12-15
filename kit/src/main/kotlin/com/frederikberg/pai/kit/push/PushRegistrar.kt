package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.api.createPushSubscription
import com.frederikberg.pai.kit.api.deletePushSubscription
import com.frederikberg.pai.kit.api.listPushSubscriptions
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable

/** What this phone knows about its own subscription: which server holds it, under which id and endpoint. */
@Serializable
data class PushRecord(
    val serverUrl: String,
    val subscriptionId: String,
    val endpoint: String,
)

/** Where [PushRecord] survives a restart; the push service may start the process with no screen. */
interface PushRecordStore {
    fun read(): PushRecord?

    fun write(record: PushRecord)

    fun clear()
}

class InMemoryPushRecordStore(
    private var record: PushRecord? = null,
) : PushRecordStore {
    override fun read() = record

    override fun write(record: PushRecord) {
        this.record = record
    }

    override fun clear() {
        record = null
    }
}

/** The endpoint and key set the distributor handed over; [pubKey] and [auth] are base64url without padding. */
data class PushEndpointInfo(
    val url: String,
    val pubKey: String,
    val auth: String,
)

/**
 * Keeps the server's record of this phone's push endpoint right. The subscription is a plain Web Push
 * one: the distributor's endpoint plus the key set the connector generated, which the server encrypts
 * to. The server lists every subscription of the caller's namespace, not only this phone's, so the
 * phone remembers the id it was given and only ever acts on that one.
 */
class PushRegistrar(
    private val records: PushRecordStore,
) {
    /** Registers [endpoint], replacing the subscription this phone registered before if the server gave a new id. */
    suspend fun register(
        api: ApiClient,
        serverUrl: String,
        endpoint: PushEndpointInfo,
        userAgent: String,
    ): String {
        val previous = records.read()
        val created =
            api.createPushSubscription(endpoint.url, endpoint.pubKey, endpoint.auth, userAgent, platform = PLATFORM)
        records.write(PushRecord(serverUrl, created.id, endpoint.url))
        if (previous != null && previous.serverUrl == serverUrl && previous.subscriptionId != created.id) {
            deleteQuietly(api, previous.subscriptionId)
        }
        return created.id
    }

    /**
     * The id of this phone's subscription if the server still holds it. The server drops one whose
     * endpoint stopped answering, and deletes one whose sign-in ended; then the phone forgets it too.
     */
    suspend fun current(
        api: ApiClient,
        serverUrl: String,
    ): String? {
        val record = records.read()?.takeIf { it.serverUrl == serverUrl } ?: return null
        val found = api.listPushSubscriptions().any { it.id == record.subscriptionId }
        if (!found) records.clear()
        return record.subscriptionId.takeIf { found }
    }

    /** Removes the subscription from the server and forgets it here, even when the server cannot be reached. */
    suspend fun unregister(api: ApiClient?) {
        val record = records.read() ?: return
        records.clear()
        if (api != null) deleteQuietly(api, record.subscriptionId)
    }

    fun record(): PushRecord? = records.read()

    fun forget() = records.clear()

    private suspend fun deleteQuietly(
        api: ApiClient,
        id: String,
    ) {
        try {
            api.deletePushSubscription(id)
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            // The server removes an endpoint that stops answering; a failed delete leaves nothing worse behind.
        }
    }

    companion object {
        /** Ties the subscription to this sign-in on the server and lets alarms reach it. */
        const val PLATFORM = "android"
    }
}
