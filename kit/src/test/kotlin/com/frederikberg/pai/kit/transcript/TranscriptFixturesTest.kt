package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.kit.fixtures.TranscriptFixtures
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptFixturesTest {
    @Test
    fun theFixtureSessionDrawsEveryKindOfRow() {
        val page = TranscriptFixtures.patterns.getValue("GET /api/session/{id}/messages")
        val messages = ContractJson.decodeFromString(ListSerializer(Message.serializer()), page)
        val rows = messages.flatMap { MessageRouting.rows(it) }

        val shapes =
            rows
                .map {
                    when (it) {
                        is TranscriptRow.Bubble -> "bubble:${it.kind}"
                        is TranscriptRow.Card -> "card:${it.kind}"
                        is TranscriptRow.Prose -> "prose"
                        is TranscriptRow.Divider -> "divider"
                        is TranscriptRow.Pending -> "pending"
                        is TranscriptRow.Question -> "question"
                        is TranscriptRow.Activity, is TranscriptRow.AnswerEnd -> "folded"
                    }
                }.toSet()
        val expected =
            setOf("divider", "prose", "question") +
                listOf(BubbleKind.Own, BubbleKind.Command, BubbleKind.Relayed).map { "bubble:$it" } +
                listOf(
                    CardKind.ToolCall,
                    CardKind.ToolResult,
                    CardKind.Thinking,
                    CardKind.System,
                    CardKind.Hooks,
                    CardKind.AgentReport,
                    CardKind.Notified,
                    CardKind.Compaction,
                    CardKind.Diff,
                ).map { "card:$it" }
        assertEquals(expected - shapes, emptySet<String>())
        assertEquals(TranscriptFixtures.messageIds, messages.map { it.id })
    }
}
