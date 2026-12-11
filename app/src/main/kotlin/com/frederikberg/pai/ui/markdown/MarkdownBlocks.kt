package com.frederikberg.pai.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.kit.markdown.FileMarkers
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.markdown.MarkdownParser
import com.frederikberg.pai.kit.markdown.Span

/**
 * Markdown as the transcript draws it, for every screen that shows an agent's words. A `pai-file:`
 * line, which names a file only a session can serve, is drawn as its path and handed to [onLink] as
 * `pai-file:<path>` when tapped.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    onLink: (String) -> Unit = {},
) {
    val segments =
        remember(markdown) {
            FileMarkers.split(markdown).map { segment ->
                segment to (segment as? FileMarkers.Segment.Text)?.let { MarkdownParser.parse(it.text) }
            }
        }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((segment, blocks) in segments) {
            when (segment) {
                is FileMarkers.Segment.Text -> MarkdownBlocks(blocks.orEmpty(), onLink = onLink)
                is FileMarkers.Segment.File ->
                    Text(
                        linked(segment.path, "pai-file:${segment.path}", onLink),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    )
            }
        }
    }
}

/** Parsed markdown blocks, top to bottom. A code block and a table never wrap: they scroll sideways. */
@Composable
fun MarkdownBlocks(
    blocks: List<MarkdownBlock>,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    onLink: (String) -> Unit = {},
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { MarkdownBlockView(it, style, onLink) }
    }
}

@Composable
private fun MarkdownBlockView(
    block: MarkdownBlock,
    style: TextStyle,
    onLink: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    when (block) {
        is MarkdownBlock.Paragraph -> Text(spans(block.spans, onLink), style = style)
        is MarkdownBlock.Heading -> {
            val heading =
                when (block.level) {
                    1 -> MaterialTheme.typography.titleLarge
                    2 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.titleSmall
                }
            Text(spans(block.spans, onLink), style = heading)
        }
        is MarkdownBlock.ListBlock ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                block.items.forEachIndexed { index, item ->
                    Row {
                        Text(
                            if (block.ordered) "${block.start + index}." else "•",
                            style = style,
                            modifier = Modifier.widthIn(min = 20.dp).padding(end = 6.dp),
                        )
                        MarkdownBlocks(item, Modifier.weight(1f), style, onLink)
                    }
                }
            }
        is MarkdownBlock.Quote ->
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(colors.outlineVariant))
                MarkdownBlocks(
                    block.blocks,
                    Modifier.padding(start = 10.dp),
                    style.copy(color = colors.onSurfaceVariant),
                    onLink,
                )
            }
        is MarkdownBlock.Code -> Monospaced(block.text)
        is MarkdownBlock.Table -> Monospaced(block.lines.joinToString("\n"))
        MarkdownBlock.Rule -> HorizontalDivider()
    }
}

/** Text that keeps its lines as written and scrolls sideways instead of wrapping. */
@Composable
fun Monospaced(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            softWrap = false,
            color = color,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        )
    }
}

@Composable
private fun spans(
    spans: List<Span>,
    onLink: (String) -> Unit,
): AnnotatedString {
    val link = MaterialTheme.colorScheme.primary
    val code = MaterialTheme.colorScheme.surfaceVariant
    return remember(spans, link, code) {
        buildAnnotatedString {
            for (span in spans) {
                val style =
                    SpanStyle(
                        fontWeight = if (span.bold) FontWeight.SemiBold else null,
                        fontStyle = if (span.italic) FontStyle.Italic else null,
                        textDecoration = if (span.strike) TextDecoration.LineThrough else null,
                        fontFamily = if (span.code) FontFamily.Monospace else null,
                        background = if (span.code) code else Color.Unspecified,
                    )
                val target = span.link
                if (target != null) {
                    withLink(
                        LinkAnnotation.Clickable(
                            target,
                            TextLinkStyles(SpanStyle(color = link, textDecoration = TextDecoration.Underline)),
                        ) { onLink(target) },
                    ) { withStyle(style) { append(span.text) } }
                } else {
                    withStyle(style) { append(span.text) }
                }
            }
        }
    }
}

@Composable
private fun linked(
    text: String,
    target: String,
    onLink: (String) -> Unit,
): AnnotatedString {
    val color = MaterialTheme.colorScheme.primary
    return remember(text, target, color) {
        buildAnnotatedString {
            withLink(
                LinkAnnotation.Clickable(target, TextLinkStyles(SpanStyle(color = color))) { onLink(target) },
            ) { append(text) }
        }
    }
}
