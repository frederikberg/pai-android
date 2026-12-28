package com.frederikberg.pai.transcript

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentPicture
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.attachments.FileChip
import com.frederikberg.pai.attachments.sentAsLabel
import com.frederikberg.pai.kit.composer.PendingState
import com.frederikberg.pai.kit.dictation.SttKind
import com.frederikberg.pai.kit.dictation.SttSegment
import com.frederikberg.pai.kit.dictation.TakeText
import com.frederikberg.pai.kit.markdown.InlineParser
import com.frederikberg.pai.kit.markdown.tables
import com.frederikberg.pai.kit.openitems.ItemMarker
import com.frederikberg.pai.kit.transcript.AttachmentRef
import com.frederikberg.pai.kit.transcript.BubbleKind
import com.frederikberg.pai.kit.transcript.CardKind
import com.frederikberg.pai.kit.transcript.ReplySegment
import com.frederikberg.pai.kit.transcript.RowBounds
import com.frederikberg.pai.kit.transcript.StepFacts
import com.frederikberg.pai.kit.transcript.Tone
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenuScope
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.Tag
import com.frederikberg.pai.ui.markdown.LocalOpenTable
import com.frederikberg.pai.ui.markdown.MarkdownBlocks
import com.frederikberg.pai.ui.markdown.ReaderText
import com.frederikberg.pai.ui.markdown.rememberSpans
import com.frederikberg.pai.ui.markdown.styled
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHueColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

object TranscriptRowTags {
    const val BUBBLE = "transcript-bubble"
    const val PROSE = "transcript-prose"
    const val LINE = "transcript-line"
    const val DIVIDER = "transcript-divider"
    const val ANSWER_END = "transcript-answer-end"
    const val PENDING = "transcript-pending"
    const val RETRY = "transcript-pending-retry"
    const val TAKE_BACK = "transcript-pending-take-back"
    const val SHOW_ALL = "transcript-show-all"
    const val MARKED = "transcript-marked"
    const val SENT_AS = "transcript-sent-as"
    const val SENT_AT = "transcript-sent-at"
}

/** What a row can ask of the screen, and the pieces other areas draw between the messages. */
class RowContext(
    val sessionId: String,
    val marked: Long?,
    /** The turn is still being answered: what stands last is not finished. */
    val running: Boolean,
    val source: AttachmentSource,
    /** Opens the sheet of a line of work, a report or a note. */
    val onOpen: (String) -> Unit,
    /** Opens the whole text of a row, to read and to select in. */
    val onShowAll: (String) -> Unit,
    val onOpenTable: (key: String, index: Int) -> Unit,
    val onCopy: (String) -> Unit,
    /** Opens a file the transcript names, with the id of the message it was tapped in. */
    val onOpenFile: (String, Long?) -> Unit,
    val onLink: (String) -> Unit,
    /** Opens "From this message" for a message; null when this session offers no such thing. */
    val onFork: ((Long) -> Unit)?,
    val onListen: (Long) -> Unit,
    val onPullBack: (String) -> Unit,
    /** Tries a message that did not get through again at once. */
    val onRetry: (String) -> Unit,
    /** Draws an open item a reply embeds; the second argument is the reply's message id. */
    val item: @Composable (ItemMarker, Long?) -> Unit,
    val listen: @Composable (Long) -> Unit,
    /** The version a picture of this path is cached under (`TranscriptPictures.versions`). */
    val pictureVersion: (String) -> Long? = { null },
)

/** The room at the sides of everything said. */
private val SIDE = 16.dp

@Composable
fun TranscriptRowView(
    row: TranscriptRow,
    context: RowContext,
) {
    if (row is TranscriptRow.AnswerEnd && row.trailing && context.running) return
    val messageId = TranscriptRow.messageIdOf(row.key)
    val marked = context.marked?.let { if (row is TranscriptRow.Activity) row.holds(it) else it == messageId } == true
    val mark = PaiColors.current.amber.solid
    Column(
        Modifier
            .fillMaxWidth()
            .then(
                if (marked) {
                    Modifier
                        .drawBehind { drawRect(mark, size = Size(3.dp.toPx(), size.height)) }
                        .testTag(TranscriptRowTags.MARKED)
                } else {
                    Modifier
                },
            ).padding(horizontal = SIDE, vertical = if (row is TranscriptRow.Activity) 2.dp else 6.dp),
    ) {
        row.timeLabel?.let { Aside(PaiTime.dayAndClock(LocalContext.current, it), Modifier.padding(bottom = 10.dp)) }
        when (row) {
            is TranscriptRow.Bubble -> Bubble(row, context, messageId)
            is TranscriptRow.Prose -> Prose(row, context, messageId)
            is TranscriptRow.Question -> context.item(row.marker, messageId)
            is TranscriptRow.AnswerEnd -> AnswerEnd(row, context)
            is TranscriptRow.Activity -> ActivityLine(row, context.running) { context.onOpen(row.key) }
            is TranscriptRow.Card -> Card(row, context)
            is TranscriptRow.Divider -> Aside(stringResource(R.string.transcript_compacted))
            is TranscriptRow.Pending -> Pending(row, context)
        }
    }
}

/** A quiet word in the middle: a time, a boundary. */
@Composable
private fun Aside(
    text: String,
    modifier: Modifier = Modifier,
) = Text(
    text,
    style = PaiType.meta,
    color = PaiColors.current.on3,
    textAlign = TextAlign.Center,
    modifier = modifier.fillMaxWidth().padding(vertical = 4.dp).testTag(TranscriptRowTags.DIVIDER),
)

/** The pixel height of [lines] lines of [style], read off the font in use. */
@Composable
internal fun linesHeightPx(
    lines: Int,
    style: TextStyle,
): Int = with(LocalDensity.current) { (style.lineHeight.toPx() * lines).toInt() }

/** The way to the rest of a text that is not shown whole. */
@Composable
internal fun ShowAll(
    modifier: Modifier = Modifier,
    color: Color = PaiColors.current.accentText,
    onClick: () -> Unit,
) = Box(
    modifier
        .clip(PaiShapes.chip)
        .clickable(role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp),
    contentAlignment = Alignment.CenterStart,
) { Text(stringResource(R.string.transcript_show_all), style = PaiType.button, color = color) }

/** What a message offers: always its text, an answer also its voice, and going on from it where the session can. */
@Composable
private fun PaiMenuScope.MessageItems(
    key: String,
    messageId: Long?,
    context: RowContext,
    answer: Boolean,
) {
    Item(stringResource(R.string.transcript_copy), PaiIcons.contentCopy, Modifier.testTag(PressTags.COPY)) {
        context.onCopy(key)
    }
    Item(
        stringResource(R.string.transcript_select_text),
        PaiIcons.selectAll,
        Modifier.testTag(PressTags.SELECT),
    ) { context.onShowAll(key) }
    if (messageId == null) return
    if (answer) {
        Item(stringResource(R.string.transcript_listen), Sign.Listen.icon, Modifier.testTag(PressTags.LISTEN)) {
            context.onListen(messageId)
        }
    }
    context.onFork?.let { fork ->
        Item(
            stringResource(R.string.transcript_fork),
            Sign.FromHere.icon,
            Modifier.testTag(PressTags.FORK),
        ) {
            fork(messageId)
        }
    }
}

private val BUBBLE = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 6.dp, bottomStart = 22.dp)

/** The widest a message of the person's side gets, as a share of the row. */
private const val BUBBLE_SHARE = 0.9f

/** Lays the content out at the right, at most [BUBBLE_SHARE] of the row wide. */
private fun Modifier.onTheRight(): Modifier =
    layout { measurable, constraints ->
        val widest = (constraints.maxWidth * BUBBLE_SHARE).toInt()
        val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = widest))
        layout(constraints.maxWidth, placeable.height) {
            placeable.placeRelative(constraints.maxWidth - placeable.width, 0)
        }
    }

@Composable
private fun Bubble(
    row: TranscriptRow.Bubble,
    context: RowContext,
    messageId: Long?,
) {
    val colors = PaiColors.current
    val relayed = row.kind == BubbleKind.Relayed
    val above =
        when (row.kind) {
            BubbleKind.Resent -> stringResource(R.string.transcript_sent_again)
            BubbleKind.Relayed ->
                row.label?.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.transcript_from, it) }
                    ?: stringResource(R.string.transcript_from_another)
            else -> null
        }
    if (above != null) {
        Text(
            above,
            style = PaiType.meta,
            color = if (relayed) colors.green.text else colors.on3,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(end = 6.dp, bottom = 4.dp),
        )
    }
    PressToAct({ MessageItems(row.key, messageId, context, answer = false) }, context.onLink, Modifier.onTheRight()) {
        BubbleBox(if (relayed) colors.field else colors.accent, Modifier.testTag(TranscriptRowTags.BUBBLE)) {
            val ink = if (relayed) colors.on else colors.onAccent
            Attachments(row.attachments, context, messageId, ink)
            if (row.kind == BubbleKind.Command) {
                Tag(row.label.orEmpty(), PaiHueColors(ink, ink, ink.copy(alpha = 0.18f)))
            }
            if (row.text.shown.isNotEmpty()) {
                BoundedBox(
                    maxHeightPx = linesHeightPx(RowBounds.USER_LINES, PaiType.body),
                    cut = row.text.cut,
                    trailer = {
                        ShowAll(Modifier.testTag(TranscriptRowTags.SHOW_ALL), ink) { context.onShowAll(row.key) }
                    },
                ) {
                    BubbleText(row.text.shown, ink, context.onLink)
                }
            }
        }
    }
    // Straight under a time drawn between the rows it would say the same again.
    if (row.timeLabel == null) {
        row.at?.let {
            Text(
                PaiTime.clock(LocalContext.current, it),
                style = PaiType.meta,
                color = colors.on3,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().padding(end = 6.dp, top = 4.dp).testTag(TranscriptRowTags.SENT_AT),
            )
        }
    }
}

@Composable
private fun BubbleBox(
    fill: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier.clip(BUBBLE).background(fill).padding(horizontal = 16.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
)

private const val MIC_ID = "dictated-mic"

/**
 * The microphone a dictation marker is drawn as, scaled with the reader's text size. It sits slightly below the
 * middle of the line's box: on the middle of the lower-case words, not of the ascenders and descenders.
 */
private fun dictatedMic(ink: Color, micSize: Dp): InlineTextContent =
    InlineTextContent(Placeholder(1.1.em, 1.1.em, PlaceholderVerticalAlign.TextCenter)) {
        PaiIcon(Sign.Dictate.icon, null, Modifier.offset(y = micSize * 0.15f), tint = ink, size = micSize)
    }

/** Appends a message split around its dictation markers: the words as [appendText] draws them, each marker as the microphone. */
private fun AnnotatedString.Builder.appendSttSegments(
    segments: List<SttSegment>,
    dictated: String,
    appendText: AnnotatedString.Builder.(String) -> Unit,
) {
    for (segment in segments) {
        when (segment.kind) {
            SttKind.Text -> appendText(segment.text)
            SttKind.Dictated -> appendInlineContent(MIC_ID, dictated)
        }
    }
}

/**
 * The words of the person's own message: each dictation marker drawn as a microphone sign, the rest as text with
 * its links. The sign scales with the reader's text size and TalkBack reads "dictated" where it stands; the text
 * segments joined read exactly as the message without its markers, so a search mark lands at the same place.
 */
@Composable
private fun BubbleText(
    shown: String,
    ink: Color,
    onLink: (String) -> Unit,
) {
    val segments = remember(shown) { TakeText.splitSttMarkers(shown) }
    if (segments.none { it.kind == SttKind.Dictated }) {
        val spans = remember(shown) { InlineParser.links(shown) }
        ReaderText(rememberSpans(spans, onLink, linkColor = ink), PaiType.body, color = ink)
        return
    }
    val colors = PaiColors.current
    val mono = PaiType.mono
    val dictated = stringResource(R.string.transcript_dictated)
    val open by rememberUpdatedState(onLink)
    val density = LocalDensity.current
    val micSize = with(density) { 14.sp.toDp() }
    val text =
        remember(segments, ink, colors, mono, dictated) {
            buildAnnotatedString {
                appendSttSegments(segments, dictated) { words ->
                    append(styled(InlineParser.links(words), ink, colors, mono) { open(it) })
                }
            }
        }
    val mic = remember(ink, micSize) { dictatedMic(ink, micSize) }
    ReaderText(text, PaiType.body, color = ink, inlineContent = mapOf(MIC_ID to mic))
}

/** What was sent along, above the words: pictures small, files by their name. */
@Composable
private fun Attachments(
    attachments: List<AttachmentRef>,
    context: RowContext,
    messageId: Long?,
    ink: Color,
) {
    if (attachments.isEmpty()) return
    val pictures = attachments.filter { it.isImage }
    if (pictures.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp),
        ) {
            pictures.forEach { picture ->
                AttachmentPicture(
                    context.sessionId,
                    picture.path,
                    context.source,
                    context.pictureVersion(picture.path),
                    { context.onOpenFile(picture.path, messageId) },
                    thumbnail = true,
                )
            }
        }
        pictures.mapNotNull { sentAsLabel(it.reading) }.distinct().forEach {
            Text(it, style = PaiType.meta, color = ink, modifier = Modifier.testTag(TranscriptRowTags.SENT_AS))
        }
    }
    attachments.filterNot { it.isImage }.forEach { file ->
        FileChip(file.path, { context.onOpenFile(file.path, messageId) })
    }
}

@Composable
private fun Prose(
    row: TranscriptRow.Prose,
    context: RowContext,
    messageId: Long?,
) {
    val tables =
        remember(row.segments) { row.segments.filterIsInstance<ReplySegment.Markdown>().flatMap { it.blocks.tables() } }
    PressToAct({ MessageItems(row.key, messageId, context, answer = true) }, context.onLink, Modifier.fillMaxWidth()) {
        CompositionLocalProvider(
            LocalOpenTable provides { table -> context.onOpenTable(row.key, tables.indexOfFirst { it === table }) },
        ) {
            BoundedBox(
                maxHeightPx = linesHeightPx(RowBounds.PROSE_LINES, PaiType.body),
                cut = row.cut,
                modifier = Modifier.fillMaxWidth().testTag(TranscriptRowTags.PROSE),
                trailer = { ShowAll(Modifier.testTag(TranscriptRowTags.SHOW_ALL)) { context.onShowAll(row.key) } },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnswerEnd(
    row: TranscriptRow.AnswerEnd,
    context: RowContext,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = 32.dp)
        .padding(bottom = 8.dp)
        .testTag(TranscriptRowTags.ANSWER_END),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    context.listen(row.messageId)
    row.at?.let {
        Text(PaiTime.clock(LocalContext.current, it), style = PaiType.meta, color = PaiColors.current.on3)
    }
}

/** Something that happened, as a plain line; with a chevron, and only then, it opens. */
@Composable
private fun Card(
    row: TranscriptRow.Card,
    context: RowContext,
) {
    if (row.facts == StepFacts.Interrupted) return Aside(stringResource(R.string.transcript_interrupted))
    if (row.kind == CardKind.Compaction) return Compaction { context.onOpen(row.key) }
    val colors = PaiColors.current
    val failed = row.tone == Tone.Error
    val opens = row.body != null
    val text =
        when (row.kind) {
            CardKind.Notified -> stringResource(R.string.transcript_notified, row.headline)
            CardKind.AgentReport -> stringResource(R.string.transcript_report_from, row.label.orEmpty())
            else -> row.headline
        }
    val icon =
        when {
            failed -> Sign.Attention.icon
            row.kind == CardKind.Notified -> Sign.Bell.icon
            row.kind == CardKind.AgentReport -> Sign.Subagents.icon
            row.facts == StepFacts.Scheduled -> Sign.Scheduled.icon
            else -> PaiIcons.info
        }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(PaiShapes.chip)
            .then(if (opens) Modifier.clickable(role = Role.Button) { context.onOpen(row.key) } else Modifier)
            .heightIn(min = 40.dp)
            .padding(vertical = 6.dp)
            .testTag(TranscriptRowTags.LINE),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaiIcon(icon, null, tint = if (failed) colors.red.solid else colors.on2, size = 18.dp)
        Text(
            text,
            style = PaiType.body2,
            color = if (failed) colors.red.text else colors.on2,
            // A line that does not open has to show all it says.
            maxLines = if (opens) 2 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (opens) PaiIcon(PaiIcons.chevronRight, null, tint = colors.on3, size = 20.dp)
    }
}

@Composable
private fun Compaction(onShow: () -> Unit) =
    FlowRow(
        Modifier.fillMaxWidth().testTag(TranscriptRowTags.DIVIDER),
        horizontalArrangement = Arrangement.Center,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.transcript_summarised), style = PaiType.meta, color = PaiColors.current.on3)
        PaiButton(stringResource(R.string.transcript_show), onShow, style = PaiButtonStyle.Text)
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
    val own = row.ownId
    PendingMessage(
        row.text.shown,
        row.attachmentCount,
        note,
        Modifier.testTag(TranscriptRowTags.PENDING),
        failed = failed,
        onRetry = own?.takeIf { failed }?.let { { context.onRetry(it) } },
        onTakeBack = own?.takeIf { row.canPullBack }?.let { { context.onPullBack(it) } },
    )
}

/** What the person wrote and the conversation does not hold yet: their bubble, and in [note] what it waits for. */
@Composable
internal fun PendingMessage(
    text: String,
    files: Int,
    note: String,
    modifier: Modifier = Modifier,
    failed: Boolean = false,
    lines: Int = RowBounds.USER_LINES,
    onRetry: (() -> Unit)? = null,
    onTakeBack: (() -> Unit)? = null,
) {
    val colors = PaiColors.current
    Column(modifier.onTheRight(), horizontalAlignment = Alignment.End) {
        BubbleBox(colors.accent, Modifier.alpha(0.6f)) {
            if (text.isNotEmpty()) {
                PendingText(text, colors.onAccent, lines)
            }
            if (files > 0) {
                Text(
                    pluralStringResource(R.plurals.transcript_pending_files, files, files),
                    style = PaiType.meta,
                    color = colors.onAccent,
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.End, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(
                note,
                style = PaiType.meta,
                color = if (failed) colors.red.text else colors.on3,
                modifier = Modifier.padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (onRetry != null) {
                PaiButton(
                    stringResource(R.string.transcript_retry),
                    onRetry,
                    Modifier.testTag(TranscriptRowTags.RETRY),
                    PaiButtonStyle.Text,
                )
            }
            if (onTakeBack != null) {
                PaiButton(
                    stringResource(R.string.transcript_pending_pull_back),
                    onTakeBack,
                    Modifier.testTag(TranscriptRowTags.TAKE_BACK),
                    PaiButtonStyle.Text,
                )
            }
        }
    }
}

/**
 * The words of a message still on their way: each dictation marker drawn as a microphone sign, as the sent bubble
 * draws it. Without markers it is the plain text as before.
 */
@Composable
private fun PendingText(
    text: String,
    ink: Color,
    lines: Int,
) {
    val segments = remember(text) { TakeText.splitSttMarkers(text) }
    if (segments.none { it.kind == SttKind.Dictated }) {
        Text(text, style = PaiType.body.written, color = ink, maxLines = lines, overflow = TextOverflow.Ellipsis)
        return
    }
    val dictated = stringResource(R.string.transcript_dictated)
    val density = LocalDensity.current
    val micSize = with(density) { 14.sp.toDp() }
    val annotated =
        remember(segments, dictated) {
            buildAnnotatedString { appendSttSegments(segments, dictated) { append(it) } }
        }
    val mic = remember(ink, micSize) { dictatedMic(ink, micSize) }
    Text(
        annotated,
        style = PaiType.body.written,
        color = ink,
        maxLines = lines,
        overflow = TextOverflow.Ellipsis,
        inlineContent = mapOf(MIC_ID to mic),
    )
}
