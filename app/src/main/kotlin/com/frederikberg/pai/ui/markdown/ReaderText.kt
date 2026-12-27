package com.frederikberg.pai.ui.markdown

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.markdown.Span
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiTokens
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

/** The words a search looks for, marked wherever they stand in a message; empty outside a search. */
val LocalSearchWords = compositionLocalOf { emptyList<String>() }

/**
 * Where the links of one message are on the screen, so that a long press on the message can tell
 * whether it was meant for a link.
 */
class LinkMap {
    private val finders = LinkedHashSet<(Offset) -> String?>()

    internal fun add(finder: (Offset) -> String?) {
        finders += finder
    }

    internal fun remove(finder: (Offset) -> String?) {
        finders -= finder
    }

    /** The target of the link at [position], in the root's coordinates. */
    fun at(position: Offset): String? = finders.firstNotNullOfOrNull { it(position) }
}

val LocalLinkMap = staticCompositionLocalOf<LinkMap?> { null }

/** Text of a message: its links can be opened and found by a long press, and the words of a search are marked. */
@Composable
internal fun ReaderText(
    text: AnnotatedString,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    inlineContent: Map<String, InlineTextContent> = emptyMap(),
) {
    val words = LocalSearchWords.current
    val shown = remember(text, words) { text.marked(words) }
    val links = LocalLinkMap.current
    if (links == null || !shown.hasLinkAnnotations(0, shown.length)) {
        Text(
            shown,
            modifier,
            color,
            style = style.written,
            softWrap = softWrap,
            maxLines = maxLines,
            inlineContent = inlineContent,
        )
        return
    }
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val current by rememberUpdatedState(shown)
    DisposableEffect(links) {
        val find = { at: Offset -> current.linkAt(at, place, layout) }
        links.add(find)
        onDispose { links.remove(find) }
    }
    Text(
        shown,
        modifier.onGloballyPositioned { place = it },
        color,
        style = style.written,
        softWrap = softWrap,
        maxLines = maxLines,
        inlineContent = inlineContent,
        onTextLayout = { layout = it },
    )
}

private fun AnnotatedString.linkAt(
    root: Offset,
    place: LayoutCoordinates?,
    layout: TextLayoutResult?,
): String? {
    if (place == null || layout == null || !place.isAttached) return null
    val at = place.localPositionOf(generateSequence(place) { it.parentLayoutCoordinates }.last(), root)
    if (at.x < 0 || at.y < 0 || at.x > layout.size.width || at.y > layout.size.height) return null
    val offset = layout.getOffsetForPosition(at)
    return getLinkAnnotations(offset, offset + 1)
        .firstNotNullOfOrNull { (it.item as? LinkAnnotation.Clickable)?.tag }
}

/** A marker pen: the same yellow with dark ink in both modes, and on the person's own blue. */
private val MARK = SpanStyle(background = Color(0xFFFDE047), color = Color(0xFF0F172A))

/**
 * The tag `appendInlineContent` (androidx.compose.foundation.text) writes a drawn sign's ranges under; internal
 * there, so spelled out here. A hit inside such a range is the sign's alternate text, not the message's words.
 */
internal const val INLINE_CONTENT_TAG = "androidx.compose.foundation.text.inlineContent"

/** The places of [words] marked, whatever their case. A sign drawn inside the text is not words and is never marked. */
internal fun AnnotatedString.marked(words: List<String>): AnnotatedString {
    if (words.isEmpty()) return this
    // A sign drawn inside the text (the dictation microphone) carries its alternate text in the string, but it is
    // not part of the message: a hit there would be marked, and counted, where the find bar counts nothing.
    val drawn = getStringAnnotations(INLINE_CONTENT_TAG, 0, length).map { it.start to it.end }
    val hits =
        words
            .filter { it.isNotEmpty() }
            .flatMap { word ->
                generateSequence(text.indexOf(word, ignoreCase = true)) { text.indexOf(word, it + word.length, true) }
                    .takeWhile { it >= 0 }
                    .map { it to it + word.length }
            }.filterNot { (start, end) -> drawn.any { start < it.second && end > it.first } }
    if (hits.isEmpty()) return this
    return buildAnnotatedString {
        append(this@marked)
        hits.forEach { (start, end) -> addStyle(MARK, start, end) }
    }
}

/** [spans] styled for a background of the app; [linkColor] for text on a bubble of its own colour. */
@Composable
internal fun rememberSpans(
    spans: List<Span>,
    onLink: (String) -> Unit,
    linkColor: Color = PaiColors.current.accentText,
): AnnotatedString {
    val colors = PaiColors.current
    val mono = PaiType.mono
    val open by rememberUpdatedState(onLink)
    return remember(spans, linkColor, colors, mono) { styled(spans, linkColor, colors, mono) { open(it) } }
}

internal fun styled(
    spans: List<Span>,
    linkColor: Color,
    colors: PaiTokens,
    mono: TextStyle,
    onLink: (String) -> Unit,
): AnnotatedString =
    buildAnnotatedString {
        for (span in spans) {
            val style =
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.SemiBold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = if (span.strike) TextDecoration.LineThrough else null,
                    fontFamily = if (span.code) mono.fontFamily else null,
                    background = if (span.code) colors.field else Color.Unspecified,
                )
            val target = span.link
            if (target == null) {
                withStyle(style) { append(span.text) }
            } else {
                val look = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                withLink(LinkAnnotation.Clickable(target, TextLinkStyles(look)) { onLink(target) }) {
                    withStyle(style) { append(span.text) }
                }
            }
        }
    }

/** Puts text on the clipboard. Newer phones show what was copied themselves; the others are told. */
@Composable
fun rememberCopy(): (String) -> Unit {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copied = stringResource(R.string.transcript_text_copied)
    return remember(clipboard, context, copied) {
        { text ->
            clipboard.setText(AnnotatedString(text))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
