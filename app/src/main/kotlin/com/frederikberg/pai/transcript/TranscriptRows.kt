package com.frederikberg.pai.transcript

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentPicture
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.attachments.FileChip
import com.frederikberg.pai.attachments.sentAsLabel
import com.frederikberg.pai.kit.composer.PendingState
import com.frederikberg.pai.kit.openitems.ItemMarker
import com.frederikberg.pai.kit.transcript.BubbleKind
import com.frederikberg.pai.kit.transcript.CardBody
import com.frederikberg.pai.kit.transcript.CardKind
import com.frederikberg.pai.kit.transcript.ReplySegment
import com.frederikberg.pai.kit.transcript.RowBounds
import com.frederikberg.pai.kit.transcript.Tone
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.ui.markdown.MarkdownBlocks
import com.frederikberg.pai.ui.markdown.Monospaced
import com.frederikberg.pai.ui.theme.PaiColors

object TranscriptRowTags {
    const val BUBBLE = "transcript-bubble"
    const val PROSE = "transcript-prose"
    const val CARD = "transcript-card"
    const val DIVIDER = "transcript-divider"
    const val PENDING = "transcript-pending"
    const val SHOW_MORE = "transcript-show-more"
    const val MARKED = "transcript-marked"
    const val SENT_AS = "transcript-sent-as"
}

/** What a row can ask of the screen, and the pieces other areas draw inside a reply. */
class RowContext(
    val sessionId: String,
    val expanded: Set<String>,
    val marked: Long?,
    val source: AttachmentSource,
    val onToggle: (String) -> Unit,
    val onShowMore: (String) -> Unit,
    /** Opens a file the transcript names, with the id of the message it was tapped in. */
    val onOpenFile: (String, Long?) -> Unit,
    val onLink: (String) -> Unit,
    /** Opens "From this message" for a message; null when this session offers no such thing. */
    val onFork: ((Long) -> Unit)?,
    val onPullBack: (String) -> Unit,
    /** Draws an open item a reply embeds; the second argument is the reply's message id. */
    val item: @Composable (ItemMarker, Long?) -> Unit,
    val listen: @Composable (Long) -> Unit,
    /** The version a picture of this path is cached under (`TranscriptPictures.versions`). */
    val pictureVersion: (String) -> Long? = { null },
)

@Composable
fun TranscriptRowView(
    row: TranscriptRow,
    context: RowContext,
) {
    val messageId = TranscriptRow.messageIdOf(row.key)
    val marked = messageId != null && messageId == context.marked
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .then(
                if (marked) {
                    Modifier
                        .border(2.dp, PaiColors.roles.deeplinkRing, RoundedCornerShape(10.dp))
                        .padding(4.dp)
                        .testTag(TranscriptRowTags.MARKED)
                } else {
                    Modifier
                },
            ),
    ) {
        row.timeLabel?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
            )
        }
        when (row) {
            is TranscriptRow.Bubble -> Bubble(row, context, messageId)
            is TranscriptRow.Prose -> Prose(row, context, messageId)
            is TranscriptRow.Card -> Card(row, context)
            is TranscriptRow.Divider -> Divider(row)
            is TranscriptRow.Pending -> Pending(row, context)
        }
    }
}

/** The pixel height of [lines] lines of body text, read off the font in use. */
@Composable
private fun linesHeightPx(lines: Int): Int {
    val lineHeight = MaterialTheme.typography.bodyMedium.lineHeight
    return with(LocalDensity.current) { (lineHeight.toPx() * lines).toInt() }
}

@Composable
private fun ShowMore(
    key: String,
    onShowMore: (String) -> Unit,
    background: Color,
) {
    TextButton(
        onClick = { onShowMore(key) },
        modifier = Modifier.background(background).testTag(TranscriptRowTags.SHOW_MORE),
    ) { Text(stringResource(R.string.transcript_show_more)) }
}

/** The luminance at which black and white text read equally well; a bubble lighter than this carries black. */
private const val EQUAL_CONTRAST_LUMINANCE = 0.179f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Bubble(
    row: TranscriptRow.Bubble,
    context: RowContext,
    messageId: Long?,
) {
    val roles = PaiColors.roles
    val background = if (row.kind == BubbleKind.Relayed) roles.relayBubble else roles.ownBubble
    val fork = context.onFork?.takeIf { row.kind == BubbleKind.Own && messageId != null }
    val onBubble = if (background.luminance() > EQUAL_CONTRAST_LUMINANCE) Color.Black else Color.White
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .widthIn(max = 340.dp)
                .background(background, RoundedCornerShape(14.dp))
                .then(
                    if (fork !=
                        null
                    ) {
                        Modifier.combinedClickable(onClick = {}, onLongClick = { fork(messageId!!) })
                    } else {
                        Modifier
                    },
                ).padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag(TranscriptRowTags.BUBBLE),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            row.label?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = onBubble,
                )
            }
            if (row.text.shown.isNotEmpty()) {
                BoundedBox(
                    maxHeightPx = linesHeightPx(RowBounds.USER_LINES),
                    cut = row.text.cut,
                    trailer = { ShowMore(row.key, context.onShowMore, background) },
                ) { Text(row.text.shown, style = MaterialTheme.typography.bodyMedium, color = onBubble) }
            }
            row.attachments.forEach { attachment ->
                if (attachment.isImage) {
                    AttachmentPicture(
                        context.sessionId,
                        attachment.path,
                        context.source,
                        context.pictureVersion(attachment.path),
                        { context.onOpenFile(attachment.path, messageId) },
                    )
                    sentAsLabel(attachment.reading)?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.labelSmall,
                            color = onBubble.copy(alpha = 0.7f),
                            modifier = Modifier.testTag(TranscriptRowTags.SENT_AS),
                        )
                    }
                } else {
                    FileChip(attachment.path, { context.onOpenFile(attachment.path, messageId) })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Prose(
    row: TranscriptRow.Prose,
    context: RowContext,
    messageId: Long?,
) {
    val background = MaterialTheme.colorScheme.background
    val fork = context.onFork?.takeIf { messageId != null }
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (fork !=
                    null
                ) {
                    Modifier.combinedClickable(onClick = {}, onLongClick = { fork(messageId!!) })
                } else {
                    Modifier
                },
            ).testTag(TranscriptRowTags.PROSE),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BoundedBox(
            maxHeightPx = linesHeightPx(RowBounds.PROSE_LINES),
            cut = row.cut,
            trailer = { ShowMore(row.key, context.onShowMore, background) },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                row.segments.forEach { segment ->
                    when (segment) {
                        is ReplySegment.Markdown -> MarkdownBlocks(segment.blocks, onLink = context.onLink)
                        is ReplySegment.Picture ->
                            AttachmentPicture(
                                context.sessionId,
                                segment.path,
                                context.source,
                                context.pictureVersion(segment.path),
                                { context.onOpenFile(segment.path, messageId) },
                            )
                        is ReplySegment.FileChip ->
                            FileChip(segment.path, { context.onOpenFile(segment.path, messageId) })
                        is ReplySegment.Item -> context.item(segment.marker, messageId)
                    }
                }
            }
        }
        messageId?.let { context.listen(it) }
    }
}

@Composable
private fun Card(
    row: TranscriptRow.Card,
    context: RowContext,
) {
    val open = row.key in context.expanded
    val tone =
        when (row.tone) {
            Tone.Error -> PaiColors.roles.error
            Tone.Warn -> PaiColors.roles.warn
            Tone.Normal -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val body = row.body
    Column(
        Modifier
            .fillMaxWidth()
            .background(surface, RoundedCornerShape(10.dp))
            .then(if (body != null) Modifier.clickable { context.onToggle(row.key) } else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(TranscriptRowTags.CARD),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(glyph(row.kind), style = MaterialTheme.typography.labelMedium, color = tone)
            row.label?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = tone, maxLines = 1) }
            Text(
                row.headline,
                style =
                    MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (row.kind.isOutput) FontFamily.Monospace else null,
                    ),
                color = if (row.tone == Tone.Error) tone else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (body != null) Text(if (open) "▾" else "▸", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open && body != null) {
            BoundedBox(
                maxHeightPx = linesHeightPx(RowBounds.CARD_LINES),
                cut = body.cut,
                modifier = Modifier.padding(top = 6.dp),
                trailer = { ShowMore(row.key, context.onShowMore, surface) },
            ) {
                when (body) {
                    is CardBody.Plain -> Monospaced(body.text.shown)
                    is CardBody.Markdown -> MarkdownBlocks(body.blocks, onLink = context.onLink)
                }
            }
        }
    }
}

private val CardKind.isOutput: Boolean get() =
    this == CardKind.ToolCall ||
        this == CardKind.ToolResult ||
        this == CardKind.Diff

/** One mark per kind of card, the same on every card of that kind. */
private fun glyph(kind: CardKind): String =
    when (kind) {
        CardKind.ToolCall -> "▶"
        CardKind.ToolResult -> "◀"
        CardKind.Thinking -> "…"
        CardKind.System -> "ⓘ"
        CardKind.Hooks -> "⚙"
        CardKind.AgentReport -> "↳"
        CardKind.Notified -> "◆"
        CardKind.Compaction -> "≡"
        CardKind.Diff -> "±"
    }

@Composable
private fun Divider(row: TranscriptRow.Divider) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag(TranscriptRowTags.DIVIDER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider(Modifier.weight(1f))
        Text(row.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.weight(1f))
    }
}

@Composable
private fun Pending(
    row: TranscriptRow.Pending,
    context: RowContext,
) {
    val failed = row.state == PendingState.Failed
    val note =
        when {
            row.held -> stringResource(R.string.transcript_pending_held)
            row.state == PendingState.Sending -> stringResource(R.string.transcript_pending_sending)
            failed -> stringResource(R.string.transcript_pending_failed)
            else -> stringResource(R.string.transcript_pending_queued)
        }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            Modifier
                .widthIn(max = 340.dp)
                .background(PaiColors.roles.ownBubble.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag(TranscriptRowTags.PENDING),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (row.text.shown.isNotEmpty()) {
                Text(
                    row.text.shown,
                    maxLines = RowBounds.USER_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (row.attachmentCount > 0) {
                Text(
                    pluralStringResource(R.plurals.transcript_pending_files, row.attachmentCount, row.attachmentCount),
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    note,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (failed) PaiColors.roles.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val own = row.ownId
                if (own != null && row.canPullBack) {
                    TextButton(
                        onClick = { context.onPullBack(own) },
                    ) { Text(stringResource(R.string.transcript_pending_pull_back)) }
                }
            }
        }
    }
}
