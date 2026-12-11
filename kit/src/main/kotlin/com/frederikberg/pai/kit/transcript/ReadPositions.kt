package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.Session
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * A message and the distance in pixels from the top of the viewport to the top of its row; negative
 * once the row has scrolled up past the top. [rowKey] names which of the message's rows that is, for a
 * return on this phone; the server keeps only the message.
 */
data class RowPosition(
    val messageId: Long,
    val offsetPx: Int,
    val rowKey: String? = null,
)

/**
 * Where the reader was in a transcript: the message whose row was at the top of the viewport, by
 * identity. [lastSeen] is set only when the reader was at the live edge, and names the newest message
 * on screen there, so a return lands on it with whatever arrived since below it, unread, instead of
 * scrolling past it on the reader's behalf. "At the edge" is read from the list's geometry when the
 * position is taken, never from the follow latch.
 */
data class ReadAnchor(
    val top: RowPosition,
    val lastSeen: RowPosition? = null,
) {
    /** What `PUT /api/session/{id}/read-position` is sent. [hasNewer] is the window's own flag at the moment of the save: the bottom of a window that does not reach the live edge is not the end of the conversation. */
    fun payload(hasNewer: Boolean): ReadPositionPayload =
        if (!hasNewer && lastSeen != null) {
            ReadPositionPayload(lastSeen.messageId, lastSeen.offsetPx, atBottom = true)
        } else {
            ReadPositionPayload(top.messageId, top.offsetPx, atBottom = false)
        }

    companion object {
        /** The position the server holds for [session], or null when it holds none a return could land on. */
        fun persisted(session: Session): PersistedReadPosition? {
            val id = session.readPositionMessageId ?: return null
            return PersistedReadPosition(
                id,
                session.readPositionOffsetPx?.toInt() ?: 0,
                session.readPositionAtBottom == true,
                session.readPositionSavedAt?.let(::parseInstant),
            )
        }

        private fun parseInstant(iso: String): Instant? =
            try {
                OffsetDateTime.parse(iso).toInstant()
            } catch (_: DateTimeParseException) {
                null
            }
    }
}

data class ReadPositionPayload(
    val messageId: Long,
    val offsetPx: Int,
    val atBottom: Boolean,
)

/** A read position as the server last stored it. */
data class PersistedReadPosition(
    val messageId: Long,
    val offsetPx: Int,
    val atBottom: Boolean,
    val savedAt: Instant?,
) {
    fun anchor(): ReadAnchor {
        val position = RowPosition(messageId, offsetPx)
        return ReadAnchor(position, lastSeen = position.takeIf { atBottom })
    }
}

/** Where an open lands. */
sealed interface LandingTarget {
    /** The end of the transcript, following. */
    data object End : LandingTarget

    /** The message at the top of the viewport, [offsetPx] as recorded; following off. */
    data class Message(
        val messageId: Long,
        val offsetPx: Int,
        val rowKey: String? = null,
    ) : LandingTarget

    /** The last message seen at the live edge, its end at the bottom of the viewport and what arrived since below it; following off. */
    data class LastSeen(
        val messageId: Long,
    ) : LandingTarget

    /** A message the reader was sent to (a notification, a search hit): placed near the top with a lead above it and marked; following off. */
    data class Target(
        val messageId: Long,
    ) : LandingTarget

    companion object {
        /** Resolves [anchor] against the messages the window holds; anything it cannot honour is the end. */
        fun of(
            anchor: ReadAnchor?,
            loaded: Collection<Long>,
        ): LandingTarget {
            anchor ?: return End
            val lastSeen = anchor.lastSeen
            if (lastSeen != null) {
                val newerLoaded = loaded.any { it > lastSeen.messageId }
                return if (lastSeen.messageId in loaded && newerLoaded) LastSeen(lastSeen.messageId) else End
            }
            return if (anchor.top.messageId in
                loaded
            ) {
                Message(anchor.top.messageId, anchor.top.offsetPx, anchor.top.rowKey)
            } else {
                End
            }
        }
    }
}

/**
 * Every session's read position for as long as the sign-in lasts, and the rule for when a scroll may
 * replace it. A transcript screen is built anew on every visit, and the first scrolls of a visit are
 * the list's own settling at whatever it showed first: recorded, they would replace the position a
 * moment before it is restored. So a visit records only between its landing and the moment the screen
 * starts to leave, and a position goes to the server only when one was recorded since the last save,
 * so a visit that only looked never overwrites a newer position another device saved.
 */
class ReadPositions {
    private class Entry {
        var anchor: ReadAnchor? = null
        var lastOwnSave: Instant? = null
        var landed = false
        var unsaved = false
    }

    private val entries = HashMap<String, Entry>()

    private fun entry(sessionId: String) = entries.getOrPut(sessionId) { Entry() }

    @Synchronized
    fun anchor(sessionId: String): ReadAnchor? = entries[sessionId]?.anchor

    /** A screen for the session opened: nothing it scrolls counts until it has landed. */
    @Synchronized
    fun beginVisit(sessionId: String) {
        entry(sessionId).landed = false
    }

    /**
     * The anchor this visit restores: what this sign-in remembers, unless the server holds a position
     * saved after this phone's own last save, which means another device read on since. Both times are
     * the server's clock.
     */
    @Synchronized
    fun seed(
        sessionId: String,
        persisted: PersistedReadPosition?,
    ): ReadAnchor? {
        val entry = entry(sessionId)
        persisted ?: return entry.anchor
        val savedElsewhereSince =
            persisted.savedAt?.let { saved -> entry.lastOwnSave?.let { saved > it } ?: true } ?: false
        if (entry.anchor == null || savedElsewhereSince) {
            entry.anchor = persisted.anchor()
            entry.lastOwnSave = persisted.savedAt ?: entry.lastOwnSave
        }
        return entry.anchor
    }

    /** The landing has been written to the list: from here a scroll is the reader's position. */
    @Synchronized
    fun finishLanding(sessionId: String) {
        entry(sessionId).landed = true
    }

    /** The screen is going away; its own last layout passes are not the reader's position. */
    @Synchronized
    fun endVisit(sessionId: String) {
        entry(sessionId).landed = false
    }

    /** Remembers [anchor]; false when the visit is not between its landing and its end. */
    @Synchronized
    fun record(
        sessionId: String,
        anchor: ReadAnchor,
    ): Boolean {
        val entry = entry(sessionId)
        if (!entry.landed) return false
        if (entry.anchor != anchor) {
            entry.anchor = anchor
            entry.unsaved = true
        }
        return true
    }

    /** The anchor to save, once per recorded change; null when nothing was recorded since the last call. */
    @Synchronized
    fun takePendingSave(sessionId: String): ReadAnchor? {
        val entry = entries[sessionId] ?: return null
        if (!entry.unsaved) return null
        entry.unsaved = false
        return entry.anchor
    }

    /** A save the server did not take is tried again with the next one. */
    @Synchronized
    fun saveFailed(sessionId: String) {
        entry(sessionId).unsaved = true
    }

    @Synchronized
    fun saved(
        sessionId: String,
        at: Instant,
    ) {
        entry(sessionId).lastOwnSave = at
    }
}
