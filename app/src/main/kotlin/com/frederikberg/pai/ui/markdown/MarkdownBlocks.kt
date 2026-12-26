package com.frederikberg.pai.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.markdown.FileMarkers
import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.markdown.MarkdownParser
import com.frederikberg.pai.kit.markdown.Span
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

object MarkdownTags {
    const val COPY_CODE = "markdown-copy-code"
}

/**
 * Markdown as the transcript draws it, for every screen that shows an agent's words. A `pai-file:`
 * line, which names a file only a session can serve, is drawn as its name and handed to [onLink] as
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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(BLOCK_GAP)) {
        for ((segment, blocks) in segments) {
            when (segment) {
                is FileMarkers.Segment.Text -> MarkdownBlocks(blocks.orEmpty(), onLink = onLink)
                is FileMarkers.Segment.File -> {
                    val name = segment.path.substringAfterLast('/')
                    val link = remember(segment) { listOf(Span(name, link = "pai-file:${segment.path}")) }
                    ReaderText(rememberSpans(link, onLink), PaiType.body)
                }
            }
        }
    }
}

private val BLOCK_GAP = 14.dp

/** Parsed markdown blocks, top to bottom. A code block never wraps, a table only its cells: both scroll sideways. */
@Composable
fun MarkdownBlocks(
    blocks: List<MarkdownBlock>,
    modifier: Modifier = Modifier,
    style: TextStyle = PaiType.body,
    color: Color = PaiColors.current.on,
    onLink: (String) -> Unit = {},
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(BLOCK_GAP)) {
        blocks.forEach { MarkdownBlockView(it, style, color, onLink) }
    }
}

@Composable
private fun MarkdownBlockView(
    block: MarkdownBlock,
    style: TextStyle,
    color: Color,
    onLink: (String) -> Unit,
) {
    when (block) {
        is MarkdownBlock.Paragraph -> ReaderText(rememberSpans(block.spans, onLink), style, color = color)
        is MarkdownBlock.Heading -> {
            val title = PaiType.title
            val heading =
                when (block.level) {
                    1 -> title.copy(fontSize = 22.sp, lineHeight = 28.sp)
                    2 -> title.copy(fontSize = 19.sp, lineHeight = 25.sp)
                    else -> title.copy(fontSize = 17.sp, lineHeight = 23.sp)
                }
            ReaderText(
                rememberSpans(block.spans, onLink),
                heading,
                Modifier.padding(top = 4.dp).semantics { heading() },
                color,
            )
        }
        is MarkdownBlock.ListBlock ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                block.items.forEachIndexed { index, item ->
                    Row {
                        Text(
                            if (block.ordered) "${block.start + index}." else "•",
                            style = style,
                            color = color,
                            modifier = Modifier.widthIn(min = 22.dp).padding(end = 6.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            item.forEach { MarkdownBlockView(it, style, color, onLink) }
                        }
                    }
                }
            }
        is MarkdownBlock.Quote -> {
            val bar = PaiColors.current.outline
            MarkdownBlocks(
                block.blocks,
                Modifier
                    .drawBehind { drawRect(bar, size = Size(3.dp.toPx(), size.height)) }
                    .padding(start = 14.dp),
                style,
                PaiColors.current.on2,
                onLink,
            )
        }
        is MarkdownBlock.Code -> CodeBlock(block.text)
        is MarkdownBlock.Table -> MarkdownTable(block, onLink)
        MarkdownBlock.Rule -> HorizontalDivider(color = PaiColors.current.hairline)
    }
}

/** Code as it was written, never wrapped, with a button that copies it. */
@Composable
private fun CodeBlock(text: String) {
    val copy = rememberCopy()
    Box(Modifier.fillMaxWidth().clip(PaiShapes.field).background(PaiColors.current.field)) {
        Monospaced(text, Modifier.padding(end = 44.dp))
        PaiIconButton(
            PaiIcons.contentCopy,
            stringResource(R.string.transcript_copy_code),
            { copy(text) },
            Modifier.align(Alignment.TopEnd).testTag(MarkdownTags.COPY_CODE),
            tint = PaiColors.current.on2,
        )
    }
}

/** Text that keeps its lines as written and scrolls sideways instead of wrapping. */
@Composable
fun Monospaced(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = PaiColors.current.on,
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(PaiShapes.field)
            .background(PaiColors.current.field)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        ReaderText(remember(text) { AnnotatedString(text) }, PaiType.mono, color = color, softWrap = false)
    }
}
