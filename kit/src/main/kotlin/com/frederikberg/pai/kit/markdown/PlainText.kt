package com.frederikberg.pai.kit.markdown

/** Markdown as the text a person would have typed: what is copied, so no signs of the markup arrive in a mail. */
object PlainText {
    fun of(markdown: String): String =
        FileMarkers
            .split(markdown)
            .mapNotNull { segment ->
                when (segment) {
                    is FileMarkers.Segment.Text -> of(MarkdownParser.parse(segment.text)).takeIf { it.isNotEmpty() }
                    is FileMarkers.Segment.File -> segment.path.substringAfterLast('/')
                }
            }.joinToString("\n\n")

    fun of(blocks: List<MarkdownBlock>): String = blocks.joinToString("\n\n", transform = ::of)

    fun of(block: MarkdownBlock): String =
        when (block) {
            is MarkdownBlock.Paragraph -> words(block.spans)
            is MarkdownBlock.Heading -> words(block.spans)
            is MarkdownBlock.ListBlock ->
                block.items
                    .mapIndexed { index, item ->
                        val mark = if (block.ordered) "${block.start + index}. " else "• "
                        mark + item.joinToString("\n", transform = ::of).replace("\n", "\n   ")
                    }.joinToString("\n")
            is MarkdownBlock.Quote -> of(block.blocks)
            is MarkdownBlock.Code -> block.text
            // Tabs between the cells: a mail keeps them apart and a spreadsheet makes columns of them.
            is MarkdownBlock.Table ->
                (
                    listOf(
                        block.header,
                    ) + block.rows
                ).joinToString("\n") { row -> row.joinToString("\t", transform = ::words) }
            MarkdownBlock.Rule -> "———"
        }

    /** The words of [spans]; a link whose words are not its address keeps the address behind them. */
    private fun words(spans: List<Span>): String =
        spans.joinToString("") { span ->
            val link = span.link
            if (link == null || link == span.text) span.text else "${span.text} ($link)"
        }
}
