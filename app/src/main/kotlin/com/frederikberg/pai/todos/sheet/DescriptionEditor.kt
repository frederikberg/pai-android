package com.frederikberg.pai.todos.sheet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.frederikberg.pai.R
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.delay

/** A page of its own over a sheet, edge to edge. Back and [onClose] are the same. */
@Composable
internal fun OverSheet(
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) = Dialog(
    onClose,
    DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
) {
    // A window of its own starts with white symbols in the status bar, unreadable on the light page.
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    val light = PaiColors.current.bg.luminance() > 0.5f
    SideEffect {
        window?.let { WindowCompat.getInsetsController(it, it.decorView).isAppearanceLightStatusBars = light }
    }
    content()
}

/** How far a description is on its way. */
enum class Saved { Yes, Sending, Waiting }

/**
 * A todo's description, written as plain text on a page of its own. It saves itself a moment after the last key and when
 * the page is left, by whatever way; [saved] says how far that is. [onSave] answers whether the text was taken: false
 * asks again a moment later, while an earlier save is still on its way. [recording] stands in place of the line at the
 * bottom while the person dictates.
 */
@Composable
fun DescriptionEditor(
    title: String,
    text: String,
    saved: Saved,
    onSave: (String) -> Boolean,
    onClose: () -> Unit,
    recording: (@Composable (state: TextFieldState, onEnd: () -> Unit) -> Unit)? = null,
) {
    val colors = PaiColors.current
    val state = rememberTextFieldState(text)
    var dictating by rememberSaveable { mutableStateOf(false) }
    var kept by rememberSaveable { mutableStateOf(text) }
    val now = state.text.toString()
    LaunchedEffect(now) {
        if (now == kept) return@LaunchedEffect
        delay(PAUSE_MS)
        while (!onSave(now)) delay(PAUSE_MS)
        kept = now
    }

    fun leave() {
        val last = state.text.toString()
        if (last != kept) onSave(last)
        onClose()
    }
    OverSheet(::leave) {
        PaiScaffold(
            topBar = {
                PushedBar(stringResource(R.string.todos_one_description), ::leave, subtitle = title) {
                    PaiButton(
                        stringResource(R.string.todos_pick_done),
                        ::leave,
                        Modifier.testTag(TodosTags.DESCRIPTION_DONE),
                        style = PaiButtonStyle.Text,
                    )
                }
            },
            bottomBar = {
                if (dictating && recording != null) {
                    Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        recording(state) { dictating = false }
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 20.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(
                                when {
                                    now != kept || saved == Saved.Sending -> R.string.todos_one_saving
                                    saved == Saved.Waiting -> R.string.todos_one_kept
                                    else -> R.string.todos_one_saved
                                },
                            ),
                            style = PaiType.meta,
                            color = colors.on3,
                            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        if (recording != null) {
                            PaiChip(stringResource(R.string.todos_one_dictate), icon = PaiIcons.mic) {
                                dictating = true
                            }
                        }
                    }
                }
            },
        ) {
            val name = stringResource(R.string.todos_one_description)
            BasicTextField(
                state,
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .focusWhenShown()
                    .testTag(TodosTags.DESCRIPTION_FIELD)
                    .semantics { contentDescription = name },
                textStyle = PaiType.body.written.copy(color = colors.on),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
                cursorBrush = SolidColor(colors.accentText),
                decorator = { field ->
                    Box(Modifier.fillMaxSize()) {
                        if (now.isEmpty()) {
                            Text(
                                stringResource(R.string.todos_one_description_placeholder),
                                style = PaiType.body,
                                color = colors.on3,
                            )
                        }
                        field()
                    }
                },
            )
        }
    }
}

/** How long the text has to be quiet before it is saved. */
private const val PAUSE_MS = 900L
