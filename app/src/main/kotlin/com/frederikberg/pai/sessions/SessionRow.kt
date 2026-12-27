package com.frederikberg.pai.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.kit.sessions.Dot
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.markdown.LocalSearchWords
import com.frederikberg.pai.ui.markdown.marked
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/** The words for what a session is doing. */
@Composable
fun dotLabel(dot: Dot): String =
    stringResource(
        when (dot) {
            Dot.Starting -> R.string.sessions_state_starting
            Dot.Working -> R.string.sessions_state_working
            Dot.Done -> R.string.sessions_state_done
            Dot.Blocked -> R.string.sessions_state_blocked
            Dot.Error -> R.string.sessions_state_error
            Dot.Closed -> R.string.sessions_state_closed
        },
    )

/** A wire timestamp as a moment, null where it is absent or unreadable. */
fun momentOf(iso: String?): Instant? =
    try {
        iso?.let { OffsetDateTime.parse(it).toInstant() }
    } catch (_: DateTimeParseException) {
        null
    }

/**
 * One session: its dot, its name (a pin after it when pinned), when it last did anything, and under the name what it
 * is doing: waiting for the person, working or in need of attention say so in words, otherwise the line is how it
 * began. A closed one is told by its grey dot and name. Large text gives the name the whole width: the time then opens
 * the line under it.
 */
@Composable
fun SessionRow(
    session: Session,
    now: Instant,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    /** False under the heading that says it for all its rows. */
    saysWaiting: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    val context = LocalContext.current
    val dot = SessionRows.dot(session)
    val state = dotLabel(dot)
    val time =
        remember(session.lastActivityAt, session.createdAt, now, context) {
            momentOf(SessionRows.activityAt(session))?.let { PaiTime.moment(context, it, now) }
        }
    val preview = SessionRows.preview(session)
    val tokens = SessionRows.tokens(session.sessionTokens)
    val closed = dot == Dot.Closed
    val pinned = session.pinnedAt != null
    val hidden = session.hiddenAt != null
    val pinnedWords = stringResource(R.string.sessions_pinned)
    val hiddenWords = stringResource(R.string.sessions_hidden_mark)
    val tokensWords = tokens?.let { stringResource(R.string.sessions_tokens_alt, it) }
    val large = isLargeText()
    val line: AnnotatedString? =
        when (dot) {
            Dot.Blocked ->
                if (!saysWaiting) {
                    preview?.let(
                        ::AnnotatedString,
                    )
                } else {
                    said(state, SpanStyle(color = colors.amber.text, fontWeight = FontWeight.SemiBold))
                }
            Dot.Starting -> said(state, SpanStyle(color = colors.accentText, fontWeight = FontWeight.SemiBold))
            Dot.Working ->
                said(state, SpanStyle(color = colors.green.text, fontWeight = FontWeight.SemiBold))
            Dot.Error -> said(state, SpanStyle(color = colors.red.text, fontWeight = FontWeight.SemiBold))
            Dot.Closed -> preview?.let { said(it, SpanStyle(color = colors.on3)) }
            Dot.Done -> preview?.let(::AnnotatedString)
        }
    val apart = stringResource(R.string.sessions_line, "", "")
    val second =
        if (large && time != null) {
            buildAnnotatedString {
                val inWords = dot != Dot.Done && dot != Dot.Closed && (saysWaiting || dot != Dot.Blocked)
                if (inWords && line != null) append(line + AnnotatedString(apart))
                append(time)
                if (tokens != null) {
                    append(AnnotatedString(apart))
                    withStyle(SpanStyle(color = colors.on3)) { append(tokens) }
                }
                if (!inWords && line != null) append(AnnotatedString(apart) + line)
            }
        } else {
            line
        }
    val value =
        if (large) {
            null
        } else {
            when {
                time != null && tokens != null -> time + apart + tokens
                time != null -> time
                tokens != null -> tokens
                else -> null
            }
        }
    PaiRow(
        title = AnnotatedString(sessionName(session)).marked(LocalSearchWords.current),
        modifier =
            modifier.semantics {
                stateDescription =
                    listOfNotNull(
                        state,
                        Sign.Ultrafast.title.takeIf { session.kind == SessionKind.Ultrafast },
                        pinnedWords.takeIf { pinned },
                        hiddenWords.takeIf { hidden },
                        tokensWords,
                    ).joinToString(", ")
            },
        leading = { SessionDot(session.displayState) },
        trailing =
            stateSign(
                session.displayState,
            ).takeIf { it.icon != 0 }?.let { { StateSignMark(session.displayState) } },
        marks = marksOf(session),
        second = second,
        // What the session is doing is read in full; its first words are only a hint and take one line.
        secondLines = if (dot == Dot.Done || dot == Dot.Closed || !saysWaiting) 1 else Int.MAX_VALUE,
        value = value,
        atFirstLine = true,
        // A session is never both pinned and hidden: hiding unpins it.
        titleIcon = if (pinned) PaiIcons.keepFill else Sign.HideSession.icon.takeIf { hidden },
        titleStyle = PaiType.row.written.let { if (closed || hidden) it.copy(color = colors.on2) else it },
        onLongClick = onLongClick,
        onClick = onClick,
    )
}

private fun marksOf(session: Session): (@Composable FlowRowScope.() -> Unit)? {
    val ultrafast = session.kind == SessionKind.Ultrafast
    if (!ultrafast && !session.noMemory) return null
    return {
        if (ultrafast) KindMark()
        if (session.noMemory) NoMemoryMark()
    }
}

/**
 * That a session is an ultra-fast chat: the hare and the word on a capsule of the kind's hue. Where the month has
 * something to say, the capsule carries its sentence in the pace's colour instead.
 */
@Composable
fun KindMark(
    words: String = Sign.Ultrafast.title,
    ink: Color = PaiColors.current.green.text,
    container: Color = PaiColors.current.green.container,
    /** A capsule for the one word; a sentence that may wrap takes a chip's corners. */
    shape: Shape = CircleShape,
) {
    Row(
        Modifier.background(container, shape).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PaiIcon(Sign.Ultrafast.icon, null, tint = ink, size = 14.dp)
        Text(words, style = PaiType.meta.copy(fontWeight = FontWeight.SemiBold), color = ink)
    }
}

/** That a session neither reads nor leaves anything in PAI's memory. */
@Composable
fun NoMemoryMark() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PaiIcon(Sign.NoMemory.icon, null, tint = PaiColors.current.on2, size = 14.dp)
        Text(stringResource(R.string.compose_no_memory), style = PaiType.meta, color = PaiColors.current.on2)
    }
}

private fun said(
    text: String,
    style: SpanStyle,
) = buildAnnotatedString { withStyle(style) { append(text) } }
