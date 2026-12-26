package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.flow.collectLatest

/**
 * A filled text field. The text lives in [state], which the screen owns (`rememberTextFieldState()`), so no letter
 * makes a round trip through a store before it is drawn: read it with `snapshotFlow { state.text }`, empty it with
 * `state.clearText()` once what was typed is accepted.
 *
 * [label] stands over the field, [error] in red under it, [footer] inside at its bottom ("Kept as a draft", a
 * Dictate chip). [minHeight] makes a field for long text; [lines] caps how far it grows before it scrolls.
 */
@Composable
fun PaiField(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    error: String? = null,
    singleLine: Boolean = true,
    lines: Int = Int.MAX_VALUE,
    minHeight: Dp = 52.dp,
    secure: Boolean = false,
    enabled: Boolean = true,
    textStyle: TextStyle = PaiType.body,
    leadingIcon: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    interactionSource: MutableInteractionSource? = null,
) {
    val colors = PaiColors.current
    val style = textStyle.written.copy(color = if (enabled) colors.on else colors.on3)
    val decorator =
        TextFieldDecorator { field ->
            Labelled(label, error) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(PaiShapes.field)
                        .background(colors.field)
                        .heightIn(min = minHeight)
                        .padding(horizontal = 16.dp),
                ) {
                    // Only a footer competes for the height; without one a weight would hold a growing text to one line.
                    Row(
                        verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier =
                            (if (footer == null) Modifier else Modifier.weight(1f)).heightIn(
                                min =
                                    if (footer ==
                                        null
                                    ) {
                                        minHeight
                                    } else {
                                        0.dp
                                    },
                            ),
                    ) {
                        if (leadingIcon != null) {
                            PaiIcon(leadingIcon, null, Modifier.padding(vertical = 14.dp), tint = colors.on2)
                        }
                        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
                            if (state.text.isEmpty()) Text(placeholder, style = textStyle, color = colors.on3)
                            field()
                        }
                        trailing?.invoke()
                    }
                    if (footer != null) {
                        Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                            CompositionLocalProvider(LocalInField provides true, content = footer)
                        }
                    }
                }
            }
        }
    val interactions = interactionSource ?: remember { MutableInteractionSource() }
    val requester = remember { BringIntoViewRequester() }
    if (singleLine) KeepWholeFieldInView(interactions, requester)
    val described =
        modifier.fillMaxWidth().bringIntoViewRequester(requester).semantics {
            contentDescription = label ?: placeholder
            if (error != null) error(error)
        }
    if (secure) {
        BasicSecureTextField(
            state = state,
            modifier = described,
            enabled = enabled,
            inputTransformation = inputTransformation,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            interactionSource = interactions,
            cursorBrush = SolidColor(colors.accentText),
            decorator = decorator,
        )
    } else {
        BasicTextField(
            state = state,
            modifier = described,
            enabled = enabled,
            inputTransformation = inputTransformation,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits =
                if (singleLine) {
                    TextFieldLineLimits.SingleLine
                } else {
                    TextFieldLineLimits.MultiLine(maxHeightInLines = lines)
                },
            interactionSource = interactions,
            cursorBrush = SolidColor(colors.accentText),
            outputTransformation = outputTransformation,
            decorator = decorator,
        )
    }
}

/** [field] under its [label] and over its [error]. */
@Composable
private fun Labelled(
    label: String?,
    error: String?,
    field: @Composable () -> Unit,
) {
    // A field with neither keeps the height its modifier gives it: a column in between would drop it.
    if (label == null && error == null) return field()
    Column {
        val colors = PaiColors.current
        if (label != null) {
            Text(
                label,
                style = PaiType.label,
                color = colors.on2,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
        }
        field()
        if (error != null) {
            Text(
                error,
                style = PaiType.body2,
                color = colors.red.text,
                modifier = Modifier.padding(start = 4.dp, top = 6.dp),
            )
        }
    }
}

/**
 * Scrolls the filled box as a whole into view while the field has the focus, again as the keyboard comes up: by itself
 * a list only keeps the line with the cursor in view and cuts the box around it.
 */
@Composable
private fun KeepWholeFieldInView(
    interactions: InteractionSource,
    requester: BringIntoViewRequester,
) {
    val focused by interactions.collectIsFocusedAsState()
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    val board = LocalNoticeBoard.current
    LaunchedEffect(focused, density, board) {
        // A message inside a sheet takes room from the field just as the keyboard does.
        if (focused) {
            snapshotFlow { keyboard.getBottom(density) to board?.messageHeight }
                .collectLatest { requester.bringIntoView() }
        }
    }
}

/**
 * A field over a [value] kept elsewhere (a setting, a name). While it has the focus its own text counts and is
 * reported to [onValueChange]; a new [value] is taken over when the person is not typing, or at once when [revision]
 * changes (another thing is edited, a change from another device was accepted).
 */
@Composable
fun PaiField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    revision: Any? = null,
    label: String? = null,
    error: String? = null,
    singleLine: Boolean = true,
    lines: Int = Int.MAX_VALUE,
    minHeight: Dp = 52.dp,
    secure: Boolean = false,
    enabled: Boolean = true,
    textStyle: TextStyle = PaiType.body,
    leadingIcon: Int? = null,
    trailing: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
) {
    val state = rememberTextFieldState(value)
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val stored by rememberUpdatedState(value)
    val report by rememberUpdatedState(onValueChange)

    LaunchedEffect(value, revision, focused) {
        if (!focused && state.text.toString() != stored) state.setTextAndPlaceCursorAtEnd(stored)
    }
    var shownRevision by remember { mutableStateOf(revision) }
    LaunchedEffect(revision) {
        if (shownRevision != revision) {
            shownRevision = revision
            if (state.text.toString() != stored) state.setTextAndPlaceCursorAtEnd(stored)
        }
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { if (it != stored) report(it) }
    }
    PaiField(
        state = state,
        placeholder = placeholder,
        modifier = modifier,
        label = label,
        error = error,
        singleLine = singleLine,
        lines = lines,
        minHeight = minHeight,
        secure = secure,
        enabled = enabled,
        textStyle = textStyle,
        leadingIcon = leadingIcon,
        trailing = trailing,
        footer = footer,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        interactionSource = interactions,
    )
}

/** Puts the cursor into this field, and with it the keyboard up, once when it first appears; not again after a rotation. */
@Composable
fun Modifier.focusWhenShown(): Modifier {
    val requester = remember { FocusRequester() }
    var done by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(requester) {
        if (!done) {
            done = true
            requester.requestFocus()
        }
    }
    return focusRequester(requester)
}
