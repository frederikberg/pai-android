package com.frederikberg.pai.kit.settings

import java.time.DateTimeException
import java.time.Instant
import java.time.OffsetDateTime

/**
 * A time as the server writes it: ISO 8601 with its offset and up to six fractional digits. Null for
 * a missing or unreadable text, which a screen shows as "no time" rather than guessing.
 */
fun parseIsoInstant(text: String?): Instant? =
    if (text.isNullOrBlank()) {
        null
    } else {
        try {
            OffsetDateTime.parse(text).toInstant()
        } catch (e: DateTimeException) {
            null
        }
    }
