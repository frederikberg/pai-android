package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.Blocker
import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.BlockerOption
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SseStatusEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionHeaderTest {
    @Test
    fun aPromptWithOptionsIsAQuestionAndOneTheApiCannotAnswerPointsAtTheTerminal() {
        val prompt = Blocker(BlockerKind.PermissionPrompt, "Allow?", listOf(BlockerOption("1", "Yes")))
        assertTrue(BlockerBanner.of(SessionState.Blocked, prompt) is BlockerBanner.Question)
        assertTrue(
            BlockerBanner.of(SessionState.Blocked, Blocker(BlockerKind("brand_new"), "?")) is BlockerBanner.Question,
        )
        assertTrue(BlockerBanner.of(SessionState.Blocked, Blocker(BlockerKind.Unknown)) is BlockerBanner.TerminalOnly)
        assertTrue(BlockerBanner.of(SessionState.Attention, null) is BlockerBanner.TerminalOnly)
        assertNull(BlockerBanner.of(SessionState.Ready, prompt))
        assertNull(BlockerBanner.of(SessionState.Blocked, null))
    }

    @Test
    fun theStreamsWordReplacesTheRowsOnceItHasSpoken() {
        val row = session { copy(state = SessionState.Blocked, blocker = Blocker(BlockerKind.ChoicePrompt, "Pick")) }
        val header =
            SessionHeader.of(
                row,
                SseStatusEvent(SessionStatus.Active, state = SessionState.Ready),
                streamTokens = null,
            )
        assertNull(BlockerBanner.of(header.state, header.blocker))
    }

    @Test
    fun modelIdsReadAsAPersonSaysThem() {
        assertEquals("Opus 5.5", ModelLabels.label("claude-opus-5-5"))
        assertEquals("Sonnet 4.6", ModelLabels.label("claude-sonnet-4-6-20260101"))
        assertEquals("Hermes · Kimi", ModelLabels.label("hermes:kimi"))
        assertEquals("Vibe · Large", ModelLabels.label("vibe:large"))
        assertEquals(
            "Haiku 5.5",
            ModelLabels.badge(pending = "claude-haiku-5-5", live = "claude-opus-5", alias = "opus"),
        )
    }

    @Test
    fun onlyAConversationOfItsOwnOffersCloneAndReset() {
        val conversation = session { copy(claudeSessionId = "c1", kind = SessionKind.Conversation) }
        assertTrue(MessageFork.isOffered(conversation))
        assertFalse(MessageFork.isOffered(conversation.copy(noMemory = true)))
        assertFalse(MessageFork.isOffered(conversation.copy(transferredToSessionId = "s2")))
        assertFalse(MessageFork.isOffered(conversation.copy(kind = SessionKind.Subagent)))
        assertFalse(MessageFork.isOffered(conversation.copy(model = "hermes:kimi")))
        assertFalse(MessageFork.isOffered(conversation.copy(model = "vibe:large")))
        assertFalse(MessageFork.isOffered(conversation.copy(claudeSessionId = null)))
    }
}
