package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.kit.composer.PendingState
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.openitems.ItemMarker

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

    /** An open item the reply asks or suggests, drawn by the open items' own card. */
    data class Item(
        val marker: ItemMarker,
    ) : ReplySegment
}

/**
 * One row of the transcript. A message is one or several rows (an assistant turn is its thinking, each
 * tool call and its reply), and every row has a key that is stable for as long as its message exists,
 * so the list holds a reader's place by identity.
 */
sealed interface TranscriptRow {
    val key: String

    /** `HH:mm`, present only on the first row of a message that starts a new minute. */
    val timeLabel: String?

    data class Bubble(
        override val key: String,
        override val timeLabel: String?,
        val kind: BubbleKind,
        val label: String?,
        val text: Bounded,
        val attachments: List<AttachmentRef>,
    ) : TranscriptRow

    data class Prose(
        override val key: String,
        override val timeLabel: String?,
        val segments: List<ReplySegment>,
        /** The reply is longer than the slice drawn; the full text has its own screen. */
        val cut: Boolean,
    ) : TranscriptRow

    /** A one-line header that opens to its [body] when there is one. */
    data class Card(
        override val key: String,
        override val timeLabel: String?,
        val kind: CardKind,
        val tone: Tone,
        val label: String?,
        val headline: String,
        val body: CardBody?,
    ) : TranscriptRow

    /** A boundary in the conversation rather than something anyone said. */
    data class Divider(
        override val key: String,
        val label: String,
    ) : TranscriptRow {
        override val timeLabel: String? get() = null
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
        override val timeLabel: String? get() = null
    }

    fun withTimeLabel(label: String?): TranscriptRow =
        when (this) {
            is Bubble -> copy(timeLabel = label)
            is Prose -> copy(timeLabel = label)
            is Card -> copy(timeLabel = label)
            is Divider, is Pending -> this
        }

    companion object {
        /** The message a row of the transcript draws, read from its key; null for a pending send. */
        fun messageIdOf(
            key: String,
        ): Long? = if (key.startsWith("m")) key.drop(1).substringBefore(':').toLongOrNull() else null
    }
}
