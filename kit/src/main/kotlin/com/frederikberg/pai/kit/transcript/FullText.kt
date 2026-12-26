package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.kit.markdown.InlineParser
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.markdown.PlainText
import com.frederikberg.pai.kit.markdown.tables

/** One screenful-sized piece of a body too long to live in the transcript. */
sealed interface FullTextItem {
    data class Markdown(
        val block: MarkdownBlock,
    ) : FullTextItem

    data class Picture(
        val path: String,
    ) : FullTextItem

    data class FileChip(
        val path: String,
    ) : FullTextItem

    /** A run of plain lines, monospace and never wrapped. */
    data class Mono(
        val text: String,
    ) : FullTextItem
}

/** What a full text is, for its title. */
enum class FullTextKind { Answer, Message, Thought, Step, File, Report, Summary, Note }

/**
 * The whole of what a row only shows part of. It is cut into items so the screen that draws it can be a
 * list too: a megabyte of tool output is a few thousand items, never one text. [copy] is the whole as
 * plain text, and [name] the tool, command, file or sender it came from.
 */
data class FullText(
    val kind: FullTextKind,
    val name: String?,
    val items: List<FullTextItem>,
    val copy: String,
) {
    companion object {
        const val LINES_PER_CHUNK = 60
        const val CHARS_PER_CHUNK = 6_000

        /** The full body of the row or step [rowKey] of [message], or null when the key names nothing of it. */
        fun of(
            message: Message,
            rowKey: String,
        ): FullText? {
            val part = rowKey.removePrefix("m${message.id}").removePrefix(":")
            return when {
                part == "prose" || part.startsWith("prose:") || part == "end" ->
                    message.content?.let { markdown(FullTextKind.Answer, null, it) }
                part == "thinking" -> message.thinking?.trim()?.let { plain(FullTextKind.Thought, null, it) }
                part.startsWith("call:") ->
                    message.toolCalls?.firstOrNull { it.id == part.removePrefix("call:") }?.let { call ->
                        val view = ToolCards.view(call)
                        output(FullTextKind.Step, ToolText.toolName(call.name), view.body ?: view.headline)
                    }
                part.startsWith("diff:") -> diff(message, part.removePrefix("diff:").toIntOrNull())
                part.isEmpty() -> whole(message)
                else -> null
            }
        }

        /** The tables of the row [rowKey], in reading order: what its "open the whole table" counts in. */
        fun tables(
            message: Message,
            rowKey: String,
        ): List<MarkdownBlock.Table> {
            val part = rowKey.removePrefix("m${message.id}").removePrefix(":")
            val content = message.content.orEmpty()
            val text =
                when {
                    part == "prose" -> MessageRouting.textOf(content, 0)
                    part.startsWith("prose:") ->
                        part.removePrefix("prose:").toIntOrNull()?.let { MessageRouting.textOf(content, it) }
                    message.subtype == "agent_message" ->
                        MessageRouting
                            .splitLabeled(
                                content,
                            ).second
                            .ifEmpty { content }
                    else -> content
                }
            return MessageRouting
                .segments(text.orEmpty())
                .filterIsInstance<ReplySegment.Markdown>()
                .flatMap { it.blocks.tables() }
        }

        private fun whole(message: Message): FullText? {
            val content = message.content.orEmpty()
            return when {
                message.type == MessageType.User && message.subtype == "agent_message" -> {
                    val (sender, report) = MessageRouting.splitLabeled(content)
                    markdown(FullTextKind.Report, sender, report.ifEmpty { content })
                }
                message.type == MessageType.User && message.subtype == "command" -> {
                    val (name, arguments) = MessageRouting.commandParts(content)
                    plain(FullTextKind.Message, name, arguments)
                }
                message.type == MessageType.User ->
                    plain(FullTextKind.Message, null, AttachmentPaths.extract(content).text)
                message.type == MessageType.ToolResult ->
                    message.toolResult?.let {
                        val text =
                            if (it.toolName.equals(
                                    "read",
                                    true,
                                )
                            ) {
                                ToolText.stripLineNumbers(it.content)
                            } else {
                                it.content
                            }
                        output(FullTextKind.Step, ToolText.toolName(it.toolName), ToolText.stripAnsi(text))
                    }
                message.type == MessageType.System && message.subtype == "compact_summary" ->
                    markdown(FullTextKind.Summary, null, content)
                message.type == MessageType.System && message.subtype == "hook" ->
                    message.hookSummary?.let { output(FullTextKind.Step, null, it.errors.joinToString("\n")) }
                message.type == MessageType.System -> plain(FullTextKind.Note, null, ToolText.stripAnsi(content))
                else -> null
            }
        }

        private fun diff(
            message: Message,
            index: Int?,
        ): FullText? {
            val files = message.toolResult?.bashEditDiff?.files
            val file = index?.let { files?.getOrNull(it) } ?: return null
            return output(
                FullTextKind.File,
                ToolText.abbreviatingHome(file.filePath),
                file.hunks.joinToString("\n") { it.lines.joinToString("\n") },
            )
        }

        private fun markdown(
            kind: FullTextKind,
            name: String?,
            text: String,
        ): FullText {
            // An open item is answered where the reply stands, not in the full text.
            val parts = generateSequence(0) { it + 1 }.map { MessageRouting.textOf(text, it) }.takeWhile { it != null }
            val shown = parts.filterNotNull().joinToString("\n\n") { it.trim('\n') }
            return FullText(kind, name, prose(shown), PlainText.of(shown))
        }

        private fun plain(
            kind: FullTextKind,
            name: String?,
            text: String,
        ) = FullText(
            kind,
            name,
            chunks(text).map { FullTextItem.Markdown(MarkdownBlock.Paragraph(InlineParser.links(it))) },
            text,
        )

        private fun output(
            kind: FullTextKind,
            name: String?,
            text: String,
        ) = FullText(kind, name, mono(text), text)

        fun prose(text: String): List<FullTextItem> =
            MessageRouting.segments(text).flatMap { segment ->
                when (segment) {
                    is ReplySegment.Markdown -> segment.blocks.flatMap(::items)
                    is ReplySegment.Picture -> listOf(FullTextItem.Picture(segment.path))
                    is ReplySegment.FileChip -> listOf(FullTextItem.FileChip(segment.path))
                }
            }

        private fun items(block: MarkdownBlock): List<FullTextItem> =
            when (block) {
                is MarkdownBlock.Code -> mono(block.text)
                else -> listOf(FullTextItem.Markdown(block))
            }

        /** Plain text as monospace chunks of bounded size. */
        fun mono(text: String): List<FullTextItem> = chunks(text).map(FullTextItem::Mono)

        private fun chunks(text: String): List<String> {
            val chunks = ArrayList<String>()
            val current = StringBuilder()
            var lines = 0

            fun flush() {
                if (current.isNotEmpty()) chunks += current.toString()
                current.clear()
                lines = 0
            }
            for (line in text.split('\n')) {
                for (piece in line.chunked(CHARS_PER_CHUNK).ifEmpty { listOf("") }) {
                    if (lines >= LINES_PER_CHUNK || current.length + piece.length > CHARS_PER_CHUNK) flush()
                    if (lines > 0) current.append('\n')
                    current.append(piece)
                    lines++
                }
            }
            flush()
            return chunks
        }
    }
}
