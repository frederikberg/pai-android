package com.frederikberg.pai.kit.transcript

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the open transcript knows that sending needs: the newest entry the person has seen (sent as
 * `seen_message_id`), and how many of the person's own entries it holds. A pending message is
 * delivered once that count has grown past what it was when the message was sent; text is never
 * compared, because what the session stores is rewritten.
 */
interface TranscriptFacts {
    /** The newest entry id of the session's transcript on this phone; null when none is loaded. */
    fun newestMessageId(sessionId: String): Long?

    /** Entries of type `user` without a subtype in the session's transcript on this phone. */
    fun userEntryCount(sessionId: String): StateFlow<Int>
}

/** Facts set by hand, for tests and for screens built before the transcript. */
class InMemoryTranscriptFacts : TranscriptFacts {
    private val newest = HashMap<String, Long>()
    private val counts = HashMap<String, MutableStateFlow<Int>>()

    fun setNewestMessageId(
        sessionId: String,
        id: Long?,
    ) {
        synchronized(newest) { if (id == null) newest.remove(sessionId) else newest[sessionId] = id }
    }

    fun setUserEntryCount(
        sessionId: String,
        count: Int,
    ) {
        countOf(sessionId).value = count
    }

    override fun newestMessageId(sessionId: String): Long? = synchronized(newest) { newest[sessionId] }

    override fun userEntryCount(sessionId: String): StateFlow<Int> = countOf(sessionId).asStateFlow()

    private fun countOf(sessionId: String): MutableStateFlow<Int> =
        synchronized(counts) { counts.getOrPut(sessionId) { MutableStateFlow(0) } }
}
