package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.transcript.ReplySegment
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptState

/** An assistant reply with something to read aloud, as the open transcript shows it. */
data class Reply(
    val messageId: Long,
    /** What the reply says, as plain text; only as long as the transcript's row shows. */
    val text: String,
) {
    /** The reply's first words, for the player to name what it is reading. */
    fun snippet(max: Int = TITLE_MAX): String {
        val plain = text.replace(WHITESPACE, " ").trim()
        if (plain.isEmpty()) return "Reply"
        return if (plain.length > max) plain.take(max).trimEnd() + "…" else plain
    }

    val title: String get() = snippet()

    private companion object {
        const val TITLE_MAX = 60
        val WHITESPACE = Regex("\\s+")
    }
}

/** What a transcript holds that is worth hearing, read from its rows: the prose of replies, never code, files or open items. */
object PlaybackReplies {
    fun of(rows: List<TranscriptRow>): List<Reply> =
        rows
            .mapNotNull { row ->
                val id = TranscriptRow.messageIdOf(row.key)
                if (row !is TranscriptRow.Prose || id == null) return@mapNotNull null
                val text =
                    row.segments
                        .filterIsInstance<ReplySegment.Markdown>()
                        .joinToString("\n\n") { segment -> segment.blocks.joinToString("\n\n", transform = ::plain) }
                        .trim()
                text.takeIf { it.isNotEmpty() }?.let { id to it }
            }.groupBy({ it.first }, { it.second })
            .map { (id, texts) -> Reply(id, texts.joinToString("\n\n")) }

    private fun plain(block: MarkdownBlock): String =
        when (block) {
            is MarkdownBlock.Paragraph -> block.spans.joinToString("") { it.text }
            is MarkdownBlock.Heading -> block.spans.joinToString("") { it.text }
            is MarkdownBlock.ListBlock ->
                block.items.joinToString(
                    "\n",
                ) { item -> item.joinToString("\n", transform = ::plain) }
            is MarkdownBlock.Quote -> block.blocks.joinToString("\n", transform = ::plain)
            is MarkdownBlock.Code, is MarkdownBlock.Table, MarkdownBlock.Rule -> ""
        }
}

/** One session's transcript as the reply watcher needs it. */
data class WatchedSession(
    /** The newest message the transcript holds, of any kind. */
    val newestMessageId: Long,
    val replies: List<Reply>,
    /** The transcript has been read. */
    val ready: Boolean,
    /** The window reaches the live edge; one that does not is history being browsed. */
    val atLiveEdge: Boolean,
) {
    companion object {
        fun of(state: TranscriptState): WatchedSession =
            WatchedSession(
                newestMessageId =
                    maxOf(
                        state.newestMessageId ?: 0,
                        state.rows.mapNotNull { TranscriptRow.messageIdOf(it.key) }.maxOrNull() ?: 0,
                    ),
                replies = PlaybackReplies.of(state.rows),
                ready = state.phase == TranscriptPhase.Ready,
                atLiveEdge = !state.hasNewer,
            )
    }
}

/**
 * Notices replies that arrive in a session with playback on. A session's first sight after the switch (or
 * a relaunch) only records where its transcript ends, so history that loads is never read out; only
 * messages past that point count as arrivals. A window that is not at the live edge catches up silently.
 */
class PlaybackReplyWatcher {
    private val seenUpTo = HashMap<String, Long>()

    /** The replies that arrived since the last call, for sessions whose autoplay is on, oldest first. */
    fun arrivals(
        modes: Map<String, SessionPlayback>,
        sessions: Map<String, WatchedSession>,
    ): List<QueuedReply> {
        seenUpTo.keys.retainAll(modes.keys)
        val arrived = ArrayList<QueuedReply>()
        for ((sessionId, mode) in modes.toSortedMap()) {
            val watched = sessions[sessionId]?.takeIf { it.ready } ?: continue
            val before = seenUpTo[sessionId]
            seenUpTo[sessionId] = maxOf(before ?: 0, watched.newestMessageId)
            if (before == null || watched.newestMessageId <= before) continue
            if (!mode.autoplay || !watched.atLiveEdge) continue
            watched.replies
                .filter { it.messageId > before }
                .mapTo(arrived) { QueuedReply(sessionId, it.messageId, it.title) }
        }
        return arrived
    }
}
