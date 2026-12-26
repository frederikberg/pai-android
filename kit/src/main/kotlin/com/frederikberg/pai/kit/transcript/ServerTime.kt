package com.frederikberg.pai.kit.transcript

import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** Timestamps as the server writes them. */
object ServerTime {
    /** The moment [iso] names, or null when there is none or it does not parse. */
    fun instant(iso: String?): Instant? {
        if (iso.isNullOrBlank()) return null
        return try {
            OffsetDateTime.parse(iso).toInstant()
        } catch (_: DateTimeParseException) {
            null
        }
    }
}
