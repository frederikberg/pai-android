package com.frederikberg.pai.kit.session

import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.composer.DiskOutboxStorage
import com.frederikberg.pai.kit.drafts.DraftStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import java.security.MessageDigest

/** What is waiting on the phone for the next sign-in: messages not yet sent and draft text the server never confirmed. */
data class Waiting(
    val messages: Int,
    val drafts: Int,
) {
    val isEmpty: Boolean get() = messages == 0 && drafts == 0

    companion object {
        val None = Waiting(0, 0)
    }
}

/**
 * The unsent work a sign-out leaves on the phone. A sign-out the server forces (a credential that
 * lapsed, a device taken off the list) keeps it for the same person to send after signing in again;
 * a sign-out the person chooses, or a different account signing in, removes it.
 *
 * Who it belongs to is a hash of the account's identity, written once the server has said who is
 * signed in. Work whose owner is not on record cannot be handed to anyone, so it goes too.
 */
class KeptWork(
    /** The area holding the outbox and the unconfirmed drafts. */
    private val files: DiskStore,
    /** Holds the owner record; lives in the same tree [discardAll] removes. */
    private val ownerRecord: DiskStore,
    /** Removes everything a sign-in left that is the person's own text: files, and typed text kept in preferences. */
    private val discardAll: () -> Unit,
) {
    private val _waiting = MutableStateFlow(Waiting.None)

    /** What the sign-in screen tells the person is kept; read again by [countWaiting]. */
    val waiting: StateFlow<Waiting> = _waiting.asStateFlow()

    /** Reads what is on disk now into [waiting]. Blocks; call off the main thread. */
    suspend fun countWaiting() {
        val messages = DiskOutboxStorage(files).loadAll().count { it.result == null }
        _waiting.value = Waiting(messages, DraftStore.unconfirmedCount(files))
    }

    /** The person signed out on purpose: nothing of theirs stays. */
    fun discard() {
        discardAll()
        ownerRecord.clear()
        _waiting.value = Waiting.None
    }

    /**
     * A new sign-in, as [identity] (null when the server did not say): the kept work stays only if it
     * is on record as this account's.
     */
    fun signedInAs(identity: String?) {
        val owner = ownerRecord.read(OWNER, Owner.serializer())?.key
        if (identity == null || owner != keyOf(identity)) discard()
        if (identity != null) adopt(identity)
        _waiting.value = Waiting.None
    }

    /** Records [identity] as the owner when nobody is on record, so work kept from a session that began earlier still has one. */
    fun adopt(identity: String) {
        if (ownerRecord.read(OWNER, Owner.serializer()) == null) {
            ownerRecord.write(OWNER, Owner.serializer(), Owner(keyOf(identity)))
        }
    }

    @Serializable
    private class Owner(
        val key: String,
    )

    private fun keyOf(identity: String): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(identity.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val OWNER = "owner"
    }
}
