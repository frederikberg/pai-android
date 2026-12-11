package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.kit.composer.PendingBubble
import com.frederikberg.pai.kit.live.SessionEventBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * The transcripts of one sign-in: a store per session opened, kept while the sign-in lasts so leaving
 * a session and coming back finds the same window, the read positions they share, and the facts the
 * composer reads about them. The few most recently opened stores are kept; an older one is dropped
 * and read again if its session is opened again.
 */
class Transcripts(
    private val remote: TranscriptRemote,
    private val scope: CoroutineScope,
    private val bus: SessionEventBus?,
    private val ownPending: (String) -> Flow<List<PendingBubble>>,
    private val labels: TimeLabels = TimeLabels(),
    /** Whether the sessions' live streams are opened; off for canned data, which serves none. */
    private val live: Boolean = true,
) : TranscriptFacts {
    private val book = TranscriptFactsBook()
    private val positions = ReadPositions()
    private val stores = LinkedHashMap<String, TranscriptStore>(KEPT, 0.75f, true)

    fun store(sessionId: String): TranscriptStore =
        synchronized(stores) {
            stores
                .getOrPut(sessionId) {
                    TranscriptStore(
                        sessionId,
                        remote,
                        scope,
                        positions,
                        book,
                        bus,
                        ownPending(sessionId),
                        labels,
                        live = live,
                    )
                }.also { trim() }
        }

    private fun trim() {
        while (stores.size > KEPT) {
            val eldest = stores.keys.first()
            stores.remove(eldest)
        }
    }

    override fun newestMessageId(sessionId: String): Long? = book.newestMessageId(sessionId)

    override fun userEntryCount(sessionId: String): StateFlow<Int> = book.userEntryCount(sessionId)

    private companion object {
        const val KEPT = 8
    }
}
