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

/**
 * The facts the transcripts of one sign-in report. The count only grows: it starts at the person's
 * entries in the first page this phone read of the session and adds each one the live stream brings
 * after that. Reading older history, trimming the window or jumping around in it changes nothing, so
 * a count taken at a send and compared later measures arrivals and nothing else.
 */
class TranscriptFactsBook : TranscriptFacts {
    private val newest = HashMap<String, Long>()
    private val counts = HashMap<String, MutableStateFlow<Int>>()

    /** The first page this phone read of the session; counts only when nothing was counted before. */
    fun opened(
        sessionId: String,
        newestId: Long?,
        userEntries: Int,
    ) {
        synchronized(counts) { if (sessionId !in counts) counts[sessionId] = MutableStateFlow(userEntries) }
        noteNewest(sessionId, newestId)
    }

    /** Entries newer than anything before arrived; [userEntries] of them are the person's. */
    fun arrived(
        sessionId: String,
        newestId: Long,
        userEntries: Int,
    ) {
        noteNewest(sessionId, newestId)
        if (userEntries > 0) countOf(sessionId).value += userEntries
    }

    private fun noteNewest(
        sessionId: String,
        id: Long?,
    ) {
        if (id == null) return
        synchronized(newest) { newest[sessionId] = maxOf(id, newest[sessionId] ?: id) }
    }

    override fun newestMessageId(sessionId: String): Long? = synchronized(newest) { newest[sessionId] }

    override fun userEntryCount(sessionId: String): StateFlow<Int> = countOf(sessionId).asStateFlow()

    private fun countOf(sessionId: String): MutableStateFlow<Int> =
        synchronized(counts) { counts.getOrPut(sessionId) { MutableStateFlow(0) } }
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
