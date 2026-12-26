package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.markdown.Span
import com.frederikberg.pai.kit.transcript.Boundary
import com.frederikberg.pai.kit.transcript.ReplySegment
import com.frederikberg.pai.kit.transcript.TranscriptRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackRepliesTest {
    private fun prose(
        id: Long,
        vararg blocks: MarkdownBlock,
    ) = TranscriptRow.Prose("m$id:prose", null, listOf(ReplySegment.Markdown(blocks.toList())), cut = false)

    private fun paragraph(text: String) = MarkdownBlock.Paragraph(listOf(Span(text)))

    @Test
    fun onlyProseWithSomethingToSayIsAReply() {
        val rows =
            listOf(
                prose(1, paragraph("Both halves are **done**.")),
                prose(2, MarkdownBlock.Code("kotlin", "val x = 1")),
                TranscriptRow.Prose("m3:prose", null, listOf(ReplySegment.Picture("a.png")), cut = false),
                TranscriptRow.Divider("d", null, Boundary.Compacted),
            )
        assertEquals(listOf(1L), PlaybackReplies.of(rows).map { it.messageId })
    }

    @Test
    fun theTitleIsTheFirstWordsCutAtASpace() {
        val long = "word ".repeat(40)
        val title = PlaybackReplies.of(listOf(prose(1, paragraph(long)))).single().title
        assertTrue(title.endsWith("…"))
        assertTrue(title.length <= 61)
        assertEquals("Reply", Reply(1, "   ").title)
    }

    private fun watched(
        newest: Long,
        vararg ids: Long,
        edge: Boolean = true,
    ) = WatchedSession(newest, ids.map { Reply(it, "reply $it") }, ready = true, atLiveEdge = edge)

    @Test
    fun historyThatLoadsIsNeverReadOutOnlyWhatArrivesAfterwards() {
        val watcher = PlaybackReplyWatcher()
        val on = mapOf("s" to SessionPlayback(autoplay = true))

        assertTrue(watcher.arrivals(on, mapOf("s" to watched(10, 4, 9))).isEmpty())
        assertEquals(
            listOf(12L),
            watcher.arrivals(on, mapOf("s" to watched(12, 4, 9, 12))).map { it.messageId },
        )
        assertTrue(watcher.arrivals(on, mapOf("s" to watched(12, 4, 9, 12))).isEmpty())
    }

    @Test
    fun withoutAutoplayOrAtTheLiveEdgeNothingArrivesButTheBaselineMoves() {
        val watcher = PlaybackReplyWatcher()
        val off = mapOf("s" to SessionPlayback(autoplay = false))
        watcher.arrivals(off, mapOf("s" to watched(10, 9)))
        assertTrue(watcher.arrivals(off, mapOf("s" to watched(12, 9, 12))).isEmpty())

        val on = mapOf("s" to SessionPlayback(autoplay = true))
        assertTrue(watcher.arrivals(on, mapOf("s" to watched(14, 12, 14, edge = false))).isEmpty())
        assertTrue(watcher.arrivals(on, mapOf("s" to watched(14, 12, 14))).isEmpty())
    }
}
