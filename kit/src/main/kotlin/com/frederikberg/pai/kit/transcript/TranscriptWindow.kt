package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.Message

/**
 * The stretch of a transcript held in memory, ascending by id. Opened from the newest page it ends at
 * the live edge and arrivals join it below. Opened around a message further back (a jump, a search
 * hit, a read position) it has newer history it does not hold, and an arrival is then only counted:
 * appending it would put two disjoint runs in one list. Older and newer history is read a page at a
 * time and joined at either end; the far end is trimmed only while the reader follows the live edge.
 */
data class TranscriptWindow(
    val messages: List<Message> = emptyList(),
    /** Messages older than the first one exist and are not held. */
    val hasOlder: Boolean = false,
    /** Messages newer than the last one exist and are not held. */
    val hasNewer: Boolean = false,
) {
    val newestId: Long? get() = messages.lastOrNull()?.id
    val oldestId: Long? get() = messages.firstOrNull()?.id

    fun holds(messageId: Long): Boolean = messages.any { it.id == messageId }

    /**
     * The window after [entries] arrived from the live stream, and how many of them were new. A known
     * id is replaced in place. A new one joins below only when the window ends at the live edge;
     * otherwise it is counted and left to paging.
     */
    fun arrived(entries: List<Message>): Pair<TranscriptWindow, Int> {
        if (entries.isEmpty()) return this to 0
        val newest = newestId ?: Long.MIN_VALUE
        val known = messages.mapTo(HashSet()) { it.id }
        val replaced =
            if (entries.any { it.id in known }) {
                messages.map { current -> entries.lastOrNull { it.id == current.id } ?: current }
            } else {
                messages
            }
        val fresh = entries.filter { it.id > newest }.distinctBy { it.id }.sortedBy { it.id }
        if (hasNewer) return copy(messages = replaced) to fresh.size
        return copy(messages = replaced + fresh) to fresh.size
    }

    /** The window with an older page joined above. Only ids below the first are taken, so a page read against a moved cursor cannot duplicate or reorder anything. */
    fun withOlder(
        page: List<Message>,
        pageSize: Int,
    ): TranscriptWindow {
        val oldest = oldestId ?: Long.MAX_VALUE
        val older = page.filter { it.id < oldest }.distinctBy { it.id }.sortedBy { it.id }
        return copy(messages = older + messages, hasOlder = page.size >= pageSize)
    }

    /** The window with a newer page joined below; a short page means it now reaches the live edge. */
    fun withNewer(
        page: List<Message>,
        pageSize: Int,
    ): TranscriptWindow {
        val newest = newestId ?: Long.MIN_VALUE
        val newer = page.filter { it.id > newest }.distinctBy { it.id }.sortedBy { it.id }
        return copy(messages = messages + newer, hasNewer = page.size >= pageSize)
    }

    /** The newest [limit] messages; what was cut is older history, read again on demand. */
    fun trimmedToNewest(limit: Int): TranscriptWindow =
        if (messages.size <= limit) this else copy(messages = messages.takeLast(limit), hasOlder = true)

    /**
     * The page read around [aroundId] folded into this window when the two overlap or touch, which
     * keeps every row already measured; otherwise the page replaces the window.
     */
    fun located(
        page: List<Message>,
        aroundId: Long,
        pageSize: Int,
    ): TranscriptWindow {
        val around = around(page, aroundId, pageSize)
        val first = around.oldestId ?: return this
        val last = around.newestId ?: return this
        val oldest = oldestId ?: return around
        val newest = newestId ?: return around
        val overlaps = first <= newest && last >= oldest
        if (!overlaps) return around
        val merged = (messages + around.messages).associateBy { it.id }.values.sortedBy { it.id }
        return TranscriptWindow(
            merged,
            hasOlder = if (first < oldest) around.hasOlder else hasOlder,
            hasNewer = if (last > newest) around.hasNewer else hasNewer,
        )
    }

    companion object {
        /** A window opened from the newest page; a full page means older history probably exists. */
        fun opened(
            tail: List<Message>,
            pageSize: Int,
        ): TranscriptWindow = TranscriptWindow(tail.sortedBy { it.id }, hasOlder = tail.size >= pageSize)

        /**
         * A window opened from the page the server answers around [aroundId]: up to half the page at or
         * before it and the rest after it, so each half that came back full means more lies beyond.
         */
        fun around(
            page: List<Message>,
            aroundId: Long,
            pageSize: Int,
        ): TranscriptWindow {
            val sorted = page.distinctBy { it.id }.sortedBy { it.id }
            val atOrBefore = sorted.count { it.id <= aroundId }
            val after = sorted.size - atOrBefore
            return TranscriptWindow(
                sorted,
                hasOlder = atOrBefore >= (pageSize + 1) / 2,
                hasNewer = after >= pageSize / 2,
            )
        }
    }
}
