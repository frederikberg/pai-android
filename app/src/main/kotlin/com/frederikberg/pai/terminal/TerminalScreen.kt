package com.frederikberg.pai.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.api.TerminalScroll
import com.frederikberg.pai.kit.terminal.TerminalActivityState
import com.frederikberg.pai.kit.terminal.TerminalArrow
import com.frederikberg.pai.kit.terminal.TerminalKeyBytes
import com.frederikberg.pai.kit.terminal.TerminalScreen
import com.frederikberg.pai.kit.terminal.TerminalState
import com.frederikberg.pai.kit.terminal.TerminalStyle
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.paddingAboveKeyboard
import com.frederikberg.pai.ui.theme.PaiPalette
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object TerminalTags {
    const val PANE = "terminal-pane"
    const val STATUS = "terminal-status"
    const val INPUT = "terminal-input"
    const val SEND = "terminal-send"
    const val JUMP_TO_LIVE = "terminal-jump-to-live"
    const val SCROLL_UP = "terminal-scroll-up"
    const val SCROLL_DOWN = "terminal-scroll-down"
    const val KEY_UP = "terminal-key-up"
    const val KEY_DOWN = "terminal-key-down"
    const val KEY_LEFT = "terminal-key-left"
    const val KEY_RIGHT = "terminal-key-right"
    const val KEY_ESCAPE = "terminal-key-escape"
    const val KEY_CONTROL = "terminal-key-control"
    const val KEY_NEW_LINE = "terminal-key-new-line"
}

private val PANE_FONT_SIZE = 12.sp
private val PANE_LINE_HEIGHT = 15.sp
private const val DIM_ALPHA = 0.6f
private const val STATUS_TICK_MS = 1_000L

/**
 * A session's terminal: the captured pane, the keys a phone has no hardware key for, and a field whose
 * text travels only when it is sent. [onSend] returns whether the server took the input, and the field
 * empties only then. The pane is a fixed 200 columns, so it scrolls sideways instead of reflowing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    state: TerminalState,
    nowMs: () -> Long,
    onSend: suspend (data: String, literal: Boolean) -> Boolean,
    onScroll: (TerminalScroll) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sessiontools_terminal_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().paddingAboveKeyboard(padding)) {
            StatusBar(state, nowMs, onScroll)
            HorizontalDivider()
            Pane(state, Modifier.weight(1f))
            HorizontalDivider()
            Input(onSend)
        }
    }
}

@Composable
private fun StatusBar(
    state: TerminalState,
    nowMs: () -> Long,
    onScroll: (TerminalScroll) -> Unit,
) {
    val now by produceState(nowMs()) {
        while (true) {
            delay(STATUS_TICK_MS)
            value = nowMs()
        }
    }
    val activity = state.activity.state(now)
    val label =
        when {
            !state.visiblyConnected -> stringResource(R.string.sessiontools_terminal_connecting)
            !state.pane.live -> stringResource(R.string.sessiontools_terminal_scrolled_back)
            activity is TerminalActivityState.Idle -> liveAgo(activity.quietMs)
            activity is TerminalActivityState.Stalled -> liveAgo(activity.quietMs)
            else -> stringResource(R.string.sessiontools_terminal_live)
        }
    val dot =
        when {
            !state.visiblyConnected -> PaiPalette.surface400
            !state.pane.live || activity is TerminalActivityState.Stalled -> PaiPalette.amber500
            else -> PaiPalette.green500
        }
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp).testTag(TerminalTags.STATUS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).background(dot, CircleShape))
        Text(
            label,
            Modifier.padding(start = 8.dp).weight(1f),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.visiblyConnected && !state.pane.live) {
            TextButton(
                onClick = { onScroll(TerminalScroll.Live) },
                modifier = Modifier.testTag(TerminalTags.JUMP_TO_LIVE),
            ) {
                Text(stringResource(R.string.sessiontools_terminal_jump_to_live))
            }
        }
        IconButton(onClick = { onScroll(TerminalScroll.Up) }, modifier = Modifier.testTag(TerminalTags.SCROLL_UP)) {
            Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.sessiontools_terminal_scroll_up))
        }
        IconButton(onClick = { onScroll(TerminalScroll.Down) }, modifier = Modifier.testTag(TerminalTags.SCROLL_DOWN)) {
            Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.sessiontools_terminal_scroll_down))
        }
    }
}

@Composable
private fun liveAgo(quietMs: Long): String {
    val seconds = (quietMs / 1_000.0).toLong()
    val ago = if (seconds < 60) "${seconds}s" else "${seconds / 60}m"
    return stringResource(R.string.sessiontools_terminal_live_ago, ago)
}

@Composable
private fun Pane(
    state: TerminalState,
    modifier: Modifier,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val background = if (dark) TerminalColors.darkBackground else TerminalColors.lightBackground
    val foreground = if (dark) TerminalColors.darkForeground else TerminalColors.lightForeground
    val text = remember(state.pane.screen, foreground) { paneText(state.pane.screen, foreground) }
    val vertical = rememberScrollState()
    val screen = state.pane.screen

    // The first frame opens at the last row with content: the prompt is at the bottom of a 50-row pane.
    LaunchedEffect(state.pane.hasFrame) {
        if (!state.pane.hasFrame || screen.lines.isEmpty()) return@LaunchedEffect
        // The scroll range only means something once layout has measured the text.
        snapshotFlow { vertical.maxValue }.first { it > 0 }
        val content = vertical.maxValue + vertical.viewportSize
        val lastBottom = (screen.lastContentLine + 1) * content / screen.lines.size
        vertical.scrollTo((lastBottom - vertical.viewportSize).coerceIn(0, vertical.maxValue))
    }
    SelectionContainer(modifier.fillMaxWidth().background(background).testTag(TerminalTags.PANE)) {
        Box(
            Modifier
                .fillMaxSize()
                .verticalScroll(vertical)
                .horizontalScroll(rememberScrollState())
                .padding(8.dp),
        ) {
            Text(
                text,
                fontFamily = FontFamily.Monospace,
                fontSize = PANE_FONT_SIZE,
                lineHeight = PANE_LINE_HEIGHT,
                color = foreground,
                softWrap = false,
            )
        }
    }
}

internal fun paneText(
    screen: TerminalScreen,
    defaultForeground: Color,
): AnnotatedString =
    buildAnnotatedString {
        screen.lines.forEachIndexed { index, line ->
            if (index > 0) append('\n')
            line.runs.forEach { run -> withStyle(spanOf(run.style, defaultForeground)) { append(run.text) } }
        }
    }

private fun spanOf(
    style: TerminalStyle,
    defaultForeground: Color,
): SpanStyle {
    val base = style.foreground?.let(TerminalColors::resolve) ?: defaultForeground
    return SpanStyle(
        color = if (style.dim) base.copy(alpha = DIM_ALPHA) else base,
        background = style.background?.let(TerminalColors::resolve) ?: Color.Unspecified,
        fontWeight = if (style.bold) FontWeight.Bold else null,
        fontStyle = if (style.italic) FontStyle.Italic else null,
        textDecoration = if (style.underline) TextDecoration.Underline else null,
    )
}

@Composable
private fun Input(onSend: suspend (String, Boolean) -> Boolean) {
    var draft by rememberSaveable { mutableStateOf("") }
    var controlArmed by remember { mutableStateOf(false) }
    // Told to the field when the text changed other than by typing, so that it takes it over while focused.
    var revision by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun key(bytes: String) {
        scope.launch { onSend(bytes, false) }
    }

    // The field empties only once the server took the text, and only of what was sent: what was typed
    // while the request was out stays.
    fun send(literal: Boolean) {
        val text = draft
        scope.launch {
            if (onSend(text + TerminalKeyBytes.SUBMIT, literal) &&
                draft.startsWith(text)
            ) {
                draft = draft.removePrefix(text)
                revision++
            }
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArrowKey(Icons.Filled.KeyboardArrowUp, R.string.sessiontools_terminal_key_up, TerminalTags.KEY_UP) {
                key(TerminalKeyBytes.arrow(TerminalArrow.Up))
            }
            ArrowKey(Icons.Filled.KeyboardArrowDown, R.string.sessiontools_terminal_key_down, TerminalTags.KEY_DOWN) {
                key(TerminalKeyBytes.arrow(TerminalArrow.Down))
            }
            ArrowKey(Icons.Filled.KeyboardArrowLeft, R.string.sessiontools_terminal_key_left, TerminalTags.KEY_LEFT) {
                key(TerminalKeyBytes.arrow(TerminalArrow.Left))
            }
            ArrowKey(
                Icons.Filled.KeyboardArrowRight,
                R.string.sessiontools_terminal_key_right,
                TerminalTags.KEY_RIGHT,
            ) {
                key(TerminalKeyBytes.arrow(TerminalArrow.Right))
            }
            TextButton(
                onClick = { key(TerminalKeyBytes.ESCAPE) },
                modifier = Modifier.testTag(TerminalTags.KEY_ESCAPE),
            ) {
                Text(stringResource(R.string.sessiontools_terminal_key_escape))
            }
            FilterChip(
                selected = controlArmed,
                onClick = { controlArmed = !controlArmed },
                label = { Text(stringResource(R.string.sessiontools_terminal_key_control)) },
                modifier = Modifier.padding(horizontal = 4.dp).testTag(TerminalTags.KEY_CONTROL),
            )
            TextButton(onClick = { send(literal = true) }, modifier = Modifier.testTag(TerminalTags.KEY_NEW_LINE)) {
                Text(stringResource(R.string.sessiontools_terminal_key_new_line))
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                PaiField(
                    value = draft,
                    onValueChange = { typed ->
                        val chord =
                            if (controlArmed && typed.length == draft.length + 1 && typed.startsWith(draft)) {
                                TerminalKeyBytes.controlChord(typed.last())
                            } else {
                                null
                            }
                        // A chord letter never lands in the field; an armed key that was not a letter disarms and types as usual.
                        controlArmed = false
                        if (chord != null) {
                            key(chord)
                            revision++
                        } else {
                            draft = typed
                        }
                    },
                    placeholder = stringResource(R.string.sessiontools_terminal_input_hint),
                    modifier = Modifier.testTag(TerminalTags.INPUT),
                    revision = revision,
                    textStyle = PaiType.mono,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send, autoCorrectEnabled = false),
                    onKeyboardAction = { send(literal = false) },
                )
            }
            IconButton(onClick = { send(literal = false) }, modifier = Modifier.testTag(TerminalTags.SEND)) {
                Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.sessiontools_terminal_send))
            }
        }
    }
}

@Composable
private fun ArrowKey(
    icon: ImageVector,
    description: Int,
    tag: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.testTag(tag)) { Icon(icon, stringResource(description)) }
}
