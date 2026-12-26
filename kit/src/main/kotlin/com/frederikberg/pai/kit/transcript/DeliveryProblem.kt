package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.kit.composer.SentMessage
import java.time.Instant

/**
 * A message the session did not take. The server keeps saying so for as long as the session lives, so it is news only
 * until something the person sent later has arrived.
 */
data class DeliveryProblem(
    /** The server's own words for what went wrong. */
    val reason: String,
    /** The server still holds the message and tries again by itself. */
    val retries: Boolean,
    /** What the person wrote, where this phone knows it; null for a message sent from another device. */
    val text: String? = null,
) {
    companion object {
        /**
         * [sent] is the last message this phone sent to the session, [firstMessage] what the session was started with,
         * [lastArrivedAt] when the newest message of the person in the transcript is from, and [onItsWay] whether one
         * is still being delivered.
         */
        fun of(
            header: SessionHeader,
            sent: SentMessage?,
            firstMessage: String?,
            lastArrivedAt: Instant?,
            onItsWay: Boolean,
        ): DeliveryProblem? {
            val reason = header.lastError ?: return null
            if (header.heldAtServer > 0) return DeliveryProblem(reason, retries = true)
            val arrivedSince = sent != null && lastArrivedAt != null && lastArrivedAt.toEpochMilli() >= sent.atMs
            if (onItsWay || arrivedSince) return null
            return DeliveryProblem(
                reason,
                retries = false,
                text = sent?.text ?: firstMessage?.takeIf { lastArrivedAt == null && it.isNotBlank() },
            )
        }
    }
}
