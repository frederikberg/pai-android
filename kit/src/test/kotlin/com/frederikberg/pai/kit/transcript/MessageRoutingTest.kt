package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.BashEditDiff
import com.frederikberg.pai.contract.BashEditDiffFile
import com.frederikberg.pai.contract.BashEditDiffHunk
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.contract.ToolCall
import com.frederikberg.pai.contract.ToolResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class MessageRoutingTest {
    private val labels = TimeLabels(ZoneOffset.UTC)

    private fun rows(message: Message) = MessageRouting.rows(message, labels)

    @Test
    fun machineryInAUserEntryIsNeverDrawnAsThePersonsOwnWords() {
        val subtypes =
            listOf("skill", "context", "image", "notification", "scheduled", "compact_context", "something_new")
        for (subtype in subtypes) {
            val drawn = rows(user(1, "text", subtype = subtype))
            assertTrue(subtype, drawn.none { it is TranscriptRow.Bubble && it.kind == BubbleKind.Own })
            assertTrue(subtype, drawn.isNotEmpty())
        }
        assertEquals(BubbleKind.Own, (rows(user(2, "hello")).single() as TranscriptRow.Bubble).kind)
    }

    @Test
    fun anAssistantTurnDrawsThinkingCallsAndReplyInOrderWithItsTimeOnTheFirstRow() {
        val message =
            Message(
                7,
                SESSION,
                MessageType.Assistant,
                timestamp = "2026-11-20T09:15:00+00:00",
                thinking = "Weighing the options",
                toolCalls = listOf(ToolCall("c1", "Bash", buildJsonObject { put("command", JsonPrimitive("ls -la")) })),
                content = "Done.",
            )

        val drawn = rows(message)

        assertEquals(listOf("m7:thinking", "m7:call:c1", "m7:prose"), drawn.map { it.key })
        assertEquals("09:15", drawn.first().timeLabel)
        assertTrue(drawn.drop(1).all { it.timeLabel == null })
        assertEquals("ls -la", (drawn[1] as TranscriptRow.Card).headline)
    }

    @Test
    fun aRecordedEditAddsOneCardPerFileBesideTheResult() {
        val diff =
            BashEditDiff(
                files =
                    listOf(
                        BashEditDiffFile(
                            "/home/alex/garden.md",
                            hunks = listOf(BashEditDiffHunk(1, 1, 1, 2, listOf(" a", "+b", "+c"))),
                        ),
                        BashEditDiffFile("/srv/new.txt", created = true),
                    ),
                moreFiles = 2,
            )
        val message =
            Message(
                9,
                SESSION,
                MessageType.ToolResult,
                toolResult = ToolResult("c1", "Bash", "ok", bashEditDiff = diff),
            )

        val drawn = rows(message).filterIsInstance<TranscriptRow.Card>()

        assertEquals(listOf(CardKind.ToolResult, CardKind.Diff, CardKind.Diff, CardKind.Diff), drawn.map { it.kind })
        assertEquals("~/garden.md · +2 −0", drawn[1].headline)
        assertTrue(drawn.last().headline.startsWith("2 more files"))
    }

    @Test
    fun aFailedToolSaysWhichToolFailed() {
        val message =
            Message(
                3,
                SESSION,
                MessageType.ToolResult,
                toolResult = ToolResult("c1", "mcp__mail__send", "refused", isError = true),
            )
        val card = rows(message).single() as TranscriptRow.Card
        assertEquals(Tone.Error, card.tone)
        assertEquals("mail: send failed", card.label)
    }

    @Test
    fun filesASendCarriesBecomeAttachmentsAndLeaveTheText() {
        val content =
            "Look at this\n\n/home/alex/.claude/attachments/s1/photo.jpg /home/alex/.claude/attachments/s1/notes.pdf"
        val bubble = rows(user(4, content)).single() as TranscriptRow.Bubble

        assertEquals("Look at this", bubble.text.shown)
        assertEquals(listOf(true, false), bubble.attachments.map { it.isImage })
    }

    @Test
    fun aReplysFileLinesBecomePicturesAndChipsWhereTheyStand() {
        val segments = MessageRouting.segments("Here:\npai-file: /tmp/chart.png\nand\npai-file: /tmp/data.csv")
        assertEquals(
            listOf("Markdown", "Picture", "Markdown", "FileChip"),
            segments.map { it::class.simpleName },
        )
    }

    @Test
    fun aLongReplyIsCutAndSaysSo() {
        val long = (1..200).joinToString("\n") { "line $it" }
        val prose = rows(reply(5, long)).single() as TranscriptRow.Prose
        assertTrue(prose.cut)
        assertTrue(FullText.of(reply(5, long), prose.key)!!.items.isNotEmpty())
    }

    @Test
    fun anAssistantEntryWithNothingInItDrawsNothing() {
        val empty = Message(6, SESSION, MessageType.Assistant, content = "  ")
        assertTrue(!MessageRouting.isShown(empty))
        assertNull(TranscriptRow.messageIdOf("p77"))
        assertEquals(6L, TranscriptRow.messageIdOf("m6:diff:0"))
    }
}
