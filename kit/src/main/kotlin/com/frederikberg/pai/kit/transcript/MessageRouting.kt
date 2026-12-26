package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.BashEditDiff
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.kit.markdown.FileMarkers
import com.frederikberg.pai.kit.markdown.MarkdownParser
import com.frederikberg.pai.kit.openitems.AnswerLines
import com.frederikberg.pai.kit.openitems.DecisionMarkers
import com.frederikberg.pai.kit.openitems.ReplyPart
import java.time.Instant

/**
 * Turns a message into the rows that draw it, routed by `type` and `subtype`. A subtype this app does
 * not know becomes a system card, never a bubble of the person's own words: a `user` entry with a
 * subtype is machinery the framework wrote, and captioning it with the start of the person's text
 * would read as their voice.
 */
object MessageRouting {
    /** A turn with nothing to show draws nothing. */
    fun isShown(message: Message): Boolean {
        if (message.type != MessageType.Assistant) return true
        return !message.content.isNullOrBlank() ||
            !message.toolCalls.isNullOrEmpty() ||
            !message.thinking.isNullOrBlank()
    }

    /** Whether [message] is something a person reads, and not work that is folded into one line. */
    fun isRead(message: Message): Boolean =
        when (message.type) {
            MessageType.Assistant -> !message.content.isNullOrBlank()
            MessageType.User -> message.subtype in setOf(null, "pai_message", "agent_message")
            else -> message.notificationMarker != null
        }

    fun rows(message: Message): List<TranscriptRow> {
        val key = "m${message.id}"
        val time = ServerTime.instant(message.timestamp)
        return when {
            message.type == MessageType.System && message.subtype == "compact" ->
                listOf(TranscriptRow.Divider(key, time, Boundary.Compacted))
            message.type == MessageType.System ->
                listOf(
                    system(key, time, message, message.subtype, message.content.orEmpty()),
                )
            message.type == MessageType.ToolResult && message.toolResult != null -> toolResult(key, time, message)
            message.type == MessageType.User -> user(key, time, message)
            message.type == MessageType.Assistant -> assistant(key, time, message)
            else -> emptyList()
        }
    }

    private fun user(
        key: String,
        time: Instant?,
        message: Message,
    ): List<TranscriptRow> {
        val content = message.content.orEmpty()
        return when (message.subtype) {
            null -> {
                val legacy = legacyLocalCommand(content)
                when {
                    legacy == null -> bubble(key, time, BubbleKind.Own, null, content)
                    legacy.first == "caveat" || legacy.second.isEmpty() -> emptyList()
                    else -> listOf(system(key, time, message, "command_output", legacy.second))
                }
            }
            "resent" -> bubble(key, time, BubbleKind.Resent, null, content)
            "agent_message" -> {
                val (sender, body) = splitLabeled(content)
                val report = body.ifEmpty { content }
                listOf(
                    TranscriptRow.Card(
                        key,
                        time,
                        CardKind.AgentReport,
                        Tone.Normal,
                        sender,
                        ToolText.firstLine(report),
                        markdownBody(report),
                    ),
                )
            }
            "pai_message" -> bubble(key, time, BubbleKind.Relayed, relayLabel(message), content)
            "command" -> {
                val (name, args) = commandParts(content)
                bubble(key, time, BubbleKind.Command, name, args)
            }
            else -> listOf(system(key, time, message, message.subtype, content))
        }
    }

    private fun bubble(
        key: String,
        time: Instant?,
        kind: BubbleKind,
        label: String?,
        content: String,
    ): List<TranscriptRow> {
        val parsed = AttachmentPaths.extract(content)
        val own = kind == BubbleKind.Own || kind == BubbleKind.Resent
        val text = if (own) AnswerLines.withoutLabels(parsed.text) else parsed.text
        val paths = parsed.paths
        if (text.isEmpty() && paths.isEmpty() && label == null) return emptyList()
        return listOf(
            TranscriptRow.Bubble(
                key,
                time,
                kind,
                label,
                Bounded.of(text, RowBounds.USER_LINES),
                paths.map { AttachmentPaths.ref(it, parsed.imageTexts[it]) },
            ),
        )
    }

    /** Who sent a relayed message; empty when the server does not say. */
    private fun relayLabel(message: Message): String {
        val meta = message.originMeta.orEmpty()
        val from = meta["from"].orEmpty()
        return when {
            from.isEmpty() -> from
            message.origin == "agent" && !meta["group"].isNullOrEmpty() -> "$from · ${meta["group"]}"
            message.origin == "magic" && meta["seat"]?.all { it.isDigit() } == true && meta["seat"]!!.isNotEmpty() ->
                "$from · seat ${meta["seat"]}"
            else -> from
        }
    }

    private fun system(
        key: String,
        time: Instant?,
        message: Message,
        subtype: String?,
        content: String,
    ): TranscriptRow {
        val hooks = if (subtype == "hook") message.hookSummary else null
        if (hooks != null) {
            val problem = hooks.hasErrors || hooks.preventedContinuation
            val body = hooks.errors.joinToString("\n")
            return TranscriptRow.Card(
                key,
                time,
                CardKind.Hooks,
                if (problem) Tone.Error else Tone.Normal,
                null,
                hooks.hookNames.joinToString(", "),
                body.takeIf { it.isNotEmpty() }?.let { CardBody.Plain(Bounded.of(it, RowBounds.CARD_LINES)) },
            )
        }
        val text = if (subtype == "command_output") ToolText.stripAnsi(content) else content
        val kind = if (subtype == "compact_summary") CardKind.Compaction else CardKind.System
        val facts =
            when (subtype) {
                "duration" -> took(text)
                "interrupt" -> StepFacts.Interrupted
                "scheduled" -> StepFacts.Scheduled
                else -> null
            }
        val body =
            when {
                kind == CardKind.Compaction -> markdownBody(text)
                facts is StepFacts.Took || facts == StepFacts.Interrupted -> null
                else -> plainBody(text)
            }
        return TranscriptRow.Card(key, time, kind, Tone.Normal, subtype, ToolText.firstLine(text), body, facts)
    }

    private val SECONDS = Regex("^\\s*(\\d+(?:\\.\\d+)?)\\s*s\\s*$")

    /** A turn's length as the server writes it: `72.4s`. */
    private fun took(text: String): StepFacts.Took? =
        SECONDS.matchEntire(text)?.let { StepFacts.Took(it.groupValues[1].toDouble()) }

    private fun toolResult(
        key: String,
        time: Instant?,
        message: Message,
    ): List<TranscriptRow> {
        val result = message.toolResult!!
        val rows = ArrayList<TranscriptRow>()
        val notice = if (message.notificationMarker != null) NotifyReply.parse(result.content) else null
        if (notice != null) {
            rows +=
                TranscriptRow.Card(
                    key,
                    time,
                    CardKind.Notified,
                    Tone.Normal,
                    null,
                    notice.title,
                    notice.body.takeIf { it.isNotEmpty() }?.let {
                        CardBody.Plain(
                            Bounded.of(it, RowBounds.CARD_LINES),
                        )
                    },
                )
        } else {
            val raw =
                if (result.toolName.equals(
                        "read",
                        ignoreCase = true,
                    )
                ) {
                    ToolText.stripLineNumbers(result.content)
                } else {
                    result.content
                }
            val text = ToolText.stripAnsi(raw)
            rows +=
                TranscriptRow.Card(
                    key,
                    time,
                    CardKind.ToolResult,
                    if (result.isError) Tone.Error else Tone.Normal,
                    null,
                    ToolText.firstLine(text),
                    text.takeIf { it.isNotBlank() }?.let { CardBody.Plain(Bounded.of(it, RowBounds.CARD_LINES)) },
                    StepFacts.Result(
                        result.toolUseId,
                        ToolCards.kindOf(result.toolName),
                        ToolText.toolName(result.toolName),
                    ),
                )
        }
        result.bashEditDiff?.let { rows += diffRows(key, time, it) }
        return rows
    }

    private fun diffRows(
        key: String,
        time: Instant?,
        diff: BashEditDiff,
    ): List<TranscriptRow> {
        if (diff.unavailable || diff.skipped || diff.shared) return emptyList()
        val rows =
            diff.files.mapIndexed { index, file ->
                val added = file.hunks.sumOf { hunk -> hunk.lines.count { it.startsWith("+") } }
                val removed = file.hunks.sumOf { hunk -> hunk.lines.count { it.startsWith("-") } }
                val body = file.hunks.joinToString("\n") { it.lines.joinToString("\n") }
                val change =
                    when {
                        file.created -> FileChange.Created
                        file.deleted -> FileChange.Deleted
                        else -> FileChange.Edited
                    }
                TranscriptRow.Card(
                    "$key:diff:$index",
                    time,
                    CardKind.Diff,
                    Tone.Normal,
                    null,
                    ToolText.abbreviatingHome(file.filePath),
                    body.takeIf { it.isNotBlank() }?.let { CardBody.Plain(Bounded.of(it, RowBounds.CARD_LINES)) },
                    StepFacts.Changed(file.filePath, change, added, removed),
                )
            }
        if (diff.moreFiles <= 0) return rows
        return rows +
            TranscriptRow.Card(
                "$key:diff:more",
                time,
                CardKind.Diff,
                Tone.Normal,
                null,
                "",
                null,
                StepFacts.MoreChanged(diff.moreFiles),
            )
    }

    private fun assistant(
        key: String,
        time: Instant?,
        message: Message,
    ): List<TranscriptRow> {
        val rows = ArrayList<TranscriptRow>()
        message.thinking?.takeIf { it.isNotBlank() }?.let { thinking ->
            val withheld = thinking.trim() == "[extended thinking]"
            rows +=
                TranscriptRow.Card(
                    "$key:thinking",
                    time,
                    CardKind.Thinking,
                    Tone.Normal,
                    null,
                    if (withheld) "" else ToolText.firstLine(thinking),
                    if (withheld) null else CardBody.Plain(Bounded.of(thinking.trim(), RowBounds.CARD_LINES)),
                    if (withheld) StepFacts.Withheld else null,
                )
        }
        message.toolCalls.orEmpty().forEach { call ->
            val view = ToolCards.view(call)
            rows +=
                TranscriptRow.Card(
                    "$key:call:${call.id}",
                    time,
                    CardKind.ToolCall,
                    Tone.Normal,
                    null,
                    view.headline,
                    view.body?.let { CardBody.Plain(Bounded.of(it, RowBounds.CARD_LINES)) },
                    StepFacts.Call(call.id, ToolCards.kindOf(call.name), ToolText.toolName(call.name)),
                )
        }
        message.content?.takeIf { it.isNotBlank() }?.let { rows += reply(key, time, it) }
        return rows
    }

    /**
     * A reply as its text and the open items it asks, each a row of its own: text is bounded, and a
     * question under a long answer must not be cut away with it.
     */
    private fun reply(
        key: String,
        time: Instant?,
        content: String,
    ): List<TranscriptRow> {
        var texts = 0
        var items = 0
        return DecisionMarkers.split(content).mapNotNull { part ->
            when (part) {
                is ReplyPart.Item -> TranscriptRow.Question("$key:item:${items++}", time, part.marker)
                is ReplyPart.Text -> {
                    val name = if (texts == 0) "$key:prose" else "$key:prose:$texts"
                    texts++
                    val bounded = Bounded.of(part.markdown.trim('\n'), RowBounds.PROSE_LINES)
                    TranscriptRow
                        .Prose(name, time, segments(bounded.shown), bounded.cut)
                        .takeIf { it.segments.isNotEmpty() }
                }
            }
        }
    }

    /** The markdown of the [index]th text of a reply, the open items it asks taken out. */
    internal fun textOf(
        content: String,
        index: Int,
    ): String? =
        DecisionMarkers
            .split(content)
            .filterIsInstance<ReplyPart.Text>()
            .getOrNull(index)
            ?.markdown

    /** A piece of a reply's markdown and the files it offers, in the order they stand. */
    fun segments(text: String): List<ReplySegment> = fileSegments(text)

    private fun fileSegments(text: String): List<ReplySegment> =
        FileMarkers.split(text).mapNotNull { segment ->
            when (segment) {
                is FileMarkers.Segment.Text ->
                    segment.text.takeIf { it.isNotBlank() }?.let { ReplySegment.Markdown(MarkdownParser.parse(it)) }
                is FileMarkers.Segment.File ->
                    if (AttachmentPaths.isPicture(
                            segment.path,
                        )
                    ) {
                        ReplySegment.Picture(segment.path)
                    } else {
                        ReplySegment.FileChip(segment.path)
                    }
            }
        }

    /**
     * What a line opens to: everything its preview cannot show. One line of the source is many on a
     * phone, so a single long paragraph has more to show as much as several lines do.
     */
    private fun plainBody(text: String): CardBody.Plain? {
        val whole = text.trim()
        if (whole == ToolText.firstLine(text) && whole.length <= RowBounds.PREVIEW_CHARS) return null
        return CardBody.Plain(Bounded.of(text, RowBounds.CARD_LINES))
    }

    private fun markdownBody(text: String): CardBody.Markdown? {
        if (text.isBlank()) return null
        val bounded = Bounded.of(text, RowBounds.CARD_LINES)
        return CardBody.Markdown(MarkdownParser.parse(bounded.shown), bounded.cut)
    }

    /** Content stored as "{label}\n\n{body}" split back apart: a sender and its report, a command and its arguments. */
    fun splitLabeled(content: String): Pair<String, String> {
        val separator = content.indexOf("\n\n")
        return if (separator < 0) content to "" else content.substring(0, separator) to content.substring(separator + 2)
    }

    private val COMMAND_NAME = Regex("<command-name>([\\s\\S]*?)</command-name>")
    private val COMMAND_ARGS = Regex("<command-args>([\\s\\S]*?)</command-args>")
    private val LOCAL_COMMAND = Regex("^<local-command-(\\w+)>([\\s\\S]*)</local-command-\\1>$")

    /** The name and arguments of a command row, whichever shape it was stored in: the clean one, or Claude Code's raw tag wrapper. */
    fun commandParts(content: String): Pair<String, String> {
        if (content.startsWith("<")) {
            return (
                COMMAND_NAME
                    .find(content)
                    ?.groupValues
                    ?.get(1)
                    ?.trim()
                    .orEmpty()
            ) to
                (
                    COMMAND_ARGS
                        .find(content)
                        ?.groupValues
                        ?.get(1)
                        ?.trim()
                        .orEmpty()
                )
        }
        return splitLabeled(content)
    }

    /** A plain user message that is really a `<local-command-*>` wrapper: its kind and the text inside. */
    private fun legacyLocalCommand(content: String): Pair<String, String>? =
        LOCAL_COMMAND.matchEntire(content.trim())?.let { it.groupValues[1] to it.groupValues[2].trim() }
}
