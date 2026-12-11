package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.api.ReadTarget
import com.frederikberg.pai.kit.api.markNotificationsRead
import com.frederikberg.pai.kit.api.postMessage
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.UUID

/** What a reply typed into a notification came to. */
sealed interface ReplyOutcome {
    data object Sent : ReplyOutcome

    /** Not sent; the text must be kept where the person can find it. */
    data class NotSent(
        val message: String,
    ) : ReplyOutcome
}

/**
 * The two things a notification lets the person do without opening the app: reply into its session,
 * and mark it read. Both run in the few seconds Android gives a tapped action.
 */
class TrayActions(
    /** The signed-in client, or null while signed out. */
    private val api: () -> ApiClient?,
    private val newMessageId: () -> String = { UUID.randomUUID().toString() },
    private val retryDelayMs: Long = RETRY_DELAY_MS,
) {
    /**
     * Sends [text] to [sessionId]. One message id is minted for the reply and every attempt reuses it,
     * so a retry after a lost answer can never send it twice. A sent reply also marks [notificationId]
     * read: the person has seen it.
     */
    suspend fun reply(
        sessionId: String,
        text: String,
        notificationId: String?,
    ): ReplyOutcome {
        val client = api() ?: return ReplyOutcome.NotSent(SIGNED_OUT)
        val message = text.trim()
        if (message.isEmpty()) return ReplyOutcome.NotSent(EMPTY)
        val id = newMessageId()
        var last: ApiError? = null
        repeat(ATTEMPTS) { attempt ->
            if (attempt > 0) delay(retryDelayMs)
            try {
                client.postMessage(id, message, sessionId)
                notificationId?.let { markRead(it) }
                return ReplyOutcome.Sent
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                last = e
                // Only a request that may not have arrived is worth sending again; a refusal stays one.
                if (e !is ApiError.Transport && (e.statusCode ?: 0) < 500) return ReplyOutcome.NotSent(e.userMessage)
            }
        }
        return ReplyOutcome.NotSent(last?.userMessage ?: NOT_SENT)
    }

    /** Marks [notificationId] read; false when it could not be. */
    suspend fun markRead(notificationId: String): Boolean {
        val client = api() ?: return false
        return try {
            client.markNotificationsRead(ReadTarget.Ids(listOf(notificationId)))
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            false
        }
    }

    companion object {
        private const val ATTEMPTS = 2
        const val RETRY_DELAY_MS = 1_500L
        const val SIGNED_OUT = "You are signed out."
        const val EMPTY = "The reply was empty."
        const val NOT_SENT = "The reply could not be sent."
    }
}
