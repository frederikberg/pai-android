package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.kit.composer.PendingState
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.openitems.ItemMarker
import java.time.Instant

/** Which of the person's own voices a bubble is. */
enum class BubbleKind {
    /** What the person typed. */
    Own,

    /** The agent's second, answered copy of a prompt typed while a turn was still running. */
    Resent,

    /** A prompt another session relayed in; the label names who sent it. */
    Relayed,

    /** A slash command or skill invocation; the label is its name. */
    Command,
}

/** What a tool call is to a person who reads along. */
enum class ToolKind { WebSearch, WebPage, File, FileSearch, Change, Command, Helper, Skill, Other }

enum class FileChange { Created, Deleted, Edited }

/** What a card of machine work says that its words alone do not: how it is counted, paired and named. */
sealed interface StepFacts {
    /** The server withholds the thought itself. */
    data object Withheld : StepFacts

    data class Call(
        val id: String,
        val tool: ToolKind,
        val name: String,
    ) : StepFacts

    data class Result(
        val callId: String,
        val tool: ToolKind,
        val name: String,
    ) : StepFacts

    data class Changed(
        val path: String,
        val change: FileChange,
        val added: Int,
        val removed: Int,
    ) : StepFacts

    /** Files changed beyond those listed. */
    data class MoreChanged(
        val files: Int,
    ) : StepFacts

    data class Took(
        val seconds: Double,
    ) : StepFacts

    /** The person stopped the reply. */
    data object Interrupted : StepFacts

    /** A prompt a schedule wrote; it says why the session acts and is never folded away. */
    data object Scheduled : StepFacts
}

/** The boundaries of a conversation. */
enum class Boundary { Compacted, }

/** What a card is about; the screen picks its glyph from this. */
enum class CardKind {
    ToolCall,
    ToolResult,
    Thinking,
    System,
    Hooks,
    AgentReport,
    Notified,
    Compaction,
    Diff,
}

enum class Tone { Normal, Error, Warn }

/** What a card opens to: plain text, or markdown for the kinds that are prose rather than output. */
sealed interface CardBody {
    val cut: Boolean

    data class Plain(
        val text: Bounded,
    ) : CardBody {
        override val cut: Boolean get() = text.cut
    }

    data class Markdown(
        val blocks: List<MarkdownBlock>,
        override val cut: Boolean,
    ) : CardBody
}

/** A piece of a reply: markdown, or a file the agent offered with a `pai-file:` line. */
sealed interface ReplySegment {
    data class Markdown(
        val blocks: List<MarkdownBlock>,
    ) : ReplySegment

    data class Picture(
        val path: String,
    ) : ReplySegment

    data class FileChip(
        val path: String,
    ) : ReplySegment
}

/**
 * One row of the transcript. A message is one or several rows (an assistant turn is its thinking, each
 * tool call and its reply), and every row has a key that is stable for as long as its message exists,
 * so the list holds a reader's place by identity.
 */
sealed interface TranscriptRow {
    val key: String

    /** When its message was written; null for a send still on its way. */
    val at: Instant?

    /** The time drawn above the row, present only where a new day or a pause is worth telling. */
    val timeLabel: Instant?

    data class Bubble(
        override val key: String,
        override val at: Instant?,
        val kind: BubbleKind,
        val label: String?,
        val text: Bounded,
        val attachments: List<AttachmentRef>,
        override val timeLabel: Instant? = null,
    ) : TranscriptRow

    data class Prose(
        override val key: String,
        override val at: Instant?,
        val segments: List<ReplySegment>,
        /** The reply is longer than the slice drawn; the full text has its own screen. */
        val cut: Boolean,
        override val timeLabel: Instant? = null,
    ) : TranscriptRow

    /** An open item the reply asks or suggests, drawn by the open items' own card. */
    data class Question(
        override val key: String,
        override val at: Instant?,
        val marker: ItemMarker,
        override val timeLabel: Instant? = null,
    ) : TranscriptRow

    /** What stands under a finished answer: the way to hear it, and when it was written. */
    data class AnswerEnd(
        override val key: String,
        override val at: Instant?,
        val messageId: Long,
        /** Nothing a person reads follows; while the turn still runs this is not the end yet. */
        val trailing: Boolean = false,
    ) : TranscriptRow {
        override val timeLabel: Instant? get() = null
    }

    /**
     * Everything done between two things a person reads, as one line. [key] is that of the first card
     * the run was shown with, and stays while the run grows at either end.
     */
    data class Activity(
        override val key: String,
        override val at: Instant?,
        val steps: List<ActivityStep>,
        val summary: ActivitySummary,
        val tookSeconds: Double? = null,
        /** Nothing a person reads follows yet: the run may still be growing. */
        val trailing: Boolean = false,
        /** The keys of every card folded into the line. */
        val cardKeys: List<String> = steps.map { it.key },
        override val timeLabel: Instant? = null,
    ) : TranscriptRow {
        val failed: Boolean get() = steps.any { it.failed }

        fun holds(messageId: Long): Boolean = cardKeys.any { messageIdOf(it) == messageId }
    }

    /** One line about something that happened; it opens to its [body] when there is one. */
    data class Card(
        override val key: String,
        override val at: Instant?,
        val kind: CardKind,
        val tone: Tone,
        val label: String?,
        val headline: String,
        val body: CardBody?,
        val facts: StepFacts? = null,
        override val timeLabel: Instant? = null,
    ) : TranscriptRow

    /** A boundary in the conversation rather than something anyone said. */
    data class Divider(
        override val key: String,
        override val at: Instant?,
        val boundary: Boundary,
    ) : TranscriptRow {
        override val timeLabel: Instant? get() = null
    }

    /**
     * A send with no transcript entry yet. [ownId] is set for a send this phone holds itself, which
     * says how far it got ([state]) and may be pulled back; without it the server reports the send
     * (another device's, or one this phone no longer tracks) and [held] says it waits for a dictation.
     */
    data class Pending(
        override val key: String,
        val text: Bounded,
        val held: Boolean,
        val ownId: String? = null,
        val state: PendingState? = null,
        val canPullBack: Boolean = false,
        val attachmentCount: Int = 0,
    ) : TranscriptRow {
        override val at: Instant? get() = null
        override val timeLabel: Instant? get() = null
    }

    fun withTimeLabel(label: Instant?): TranscriptRow =
        when (this) {
            is Bubble -> copy(timeLabel = label)
            is Prose -> copy(timeLabel = label)
            is Card -> copy(timeLabel = label)
            is Question -> copy(timeLabel = label)
            is Activity -> copy(timeLabel = label)
            is Divider, is Pending, is AnswerEnd -> this
        }

    companion object {
        /** The message a row of the transcript draws, read from its key; null for a pending send. */
        fun messageIdOf(
            key: String,
        ): Long? = if (key.startsWith("m")) key.drop(1).substringBefore(':').toLongOrNull() else null
    }
}
