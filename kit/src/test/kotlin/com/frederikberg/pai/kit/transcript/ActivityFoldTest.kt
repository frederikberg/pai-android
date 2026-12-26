package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.HookSummary
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.contract.ToolCall
import com.frederikberg.pai.contract.ToolResult
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityFoldTest {
    private fun work(
        id: Long,
        thinking: String? = null,
        tool: String? = null,
        argument: Pair<String, String> = "query" to "Braten",
    ) = Message(
        id,
        SESSION,
        MessageType.Assistant,
        thinking = thinking,
        toolCalls =
            tool?.let {
                listOf(ToolCall("c$id", it, buildJsonObject { put(argument.first, JsonPrimitive(argument.second)) }))
            },
    )

    private fun result(
        id: Long,
        callId: String,
        text: String,
        error: Boolean = false,
    ) = Message(
        id,
        SESSION,
        MessageType.ToolResult,
        toolResult = ToolResult(callId, "WebSearch", text, isError = error),
    )

    private fun system(
        id: Long,
        subtype: String,
        text: String = "",
        hooks: HookSummary? = null,
    ) = Message(id, SESSION, MessageType.System, subtype = subtype, content = text, hookSummary = hooks)

    private fun fold(
        messages: List<Message>,
        shown: List<TranscriptRow> = emptyList(),
    ) = ActivityFold.fold(messages.flatMap(MessageRouting::rows), shown)

    private fun List<TranscriptRow>.activity() = filterIsInstance<TranscriptRow.Activity>().single()

    @Test
    fun aRunIsOneLineBetweenTheQuestionAndTheAnswer() {
        val rows =
            fold(
                listOf(
                    user(1),
                    work(2, thinking = "Paprika first", tool = "WebSearch"),
                    result(3, "c2", "three pages"),
                    reply(4),
                    system(5, "duration", "19.3s"),
                ),
            )

        assertEquals(listOf("m1", "m2:thinking", "m4:prose", "m4:end"), rows.map { it.key })
        val run = rows.activity()
        assertEquals(ActivitySummary.ThoughtAndLookedUp, run.summary)
        assertEquals(listOf(StepKind.Thought, StepKind.WebSearch), run.steps.map { it.kind })
        assertEquals(19.3, run.tookSeconds!!, 0.0)
        assertFalse(run.failed)
    }

    @Test
    fun aRunKeepsItsKeyWhileItGrowsAtEitherEnd() {
        val later = listOf(work(5, tool = "WebSearch"), result(6, "c5", "ok"))
        val first = fold(later)
        val grown = fold(later + work(7, tool = "WebSearch"), first)
        val joined = fold(listOf(user(1), work(3, thinking = "Earlier")) + later + work(7, tool = "WebSearch"), grown)

        assertEquals("m5:call:c5", first.activity().key)
        assertEquals("m5:call:c5", grown.activity().key)
        assertEquals("m5:call:c5", joined.activity().key)
        assertEquals(3, joined.activity().steps.size)
        assertTrue(joined.activity().holds(3))
    }

    @Test
    fun checksThatPassedAndATurnsLengthAloneDrawNothing() {
        val passed = HookSummary(hookNames = listOf("spelling"))
        val quiet = fold(listOf(user(1), reply(2), system(3, "hook", hooks = passed), system(4, "duration", "4.0s")))
        assertEquals(listOf("m1", "m2:prose", "m2:end"), quiet.map { it.key })

        val failed = passed.copy(hasErrors = true, errors = listOf("timeout"))
        val loud = fold(listOf(user(1), reply(2), system(3, "hook", hooks = failed)))
        assertEquals(ActivitySummary.Checked, loud.activity().summary)
        assertTrue(loud.activity().failed)
    }

    @Test
    fun aLongThoughtOfOneParagraphOpens() {
        val thought = "She cooks without meat, so ".repeat(20).trim()
        val step = fold(listOf(work(1, thinking = thought))).activity().steps.single()
        assertEquals(thought, (step.parts.single().body as CardBody.Plain).text.shown)

        val note = fold(listOf(user(1), system(2, "news", thought), reply(3)))[1] as TranscriptRow.Card
        assertTrue("a note of one long line has more to show than its preview", note.body != null)
    }

    @Test
    fun aFailedStepMarksTheLineAndSaysWhatWentWrong() {
        val run = fold(listOf(work(1, tool = "WebSearch"), result(2, "c1", "timed out", error = true))).activity()
        assertTrue(run.failed)
        assertEquals("timed out", run.steps.single().preview)
    }

    @Test
    fun aQuestionUnderALongAnswerIsNotCutAwayWithIt() {
        val long = (1..100).joinToString("\n") { "line $it" }
        val rows = fold(listOf(user(1), reply(2, "$long\n\n{{D1}}")))
        assertEquals(listOf("m1", "m2:prose", "m2:item:0"), rows.map { it.key })
    }
}
