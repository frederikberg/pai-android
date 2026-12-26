package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch

/** What a sheet's content can do with the sheet around it. */
@Stable
class PaiSheetControl internal constructor(
    private val slideAway: (then: () -> Unit) -> Unit,
) {
    /** Slides the sheet away, then tells the screen it is gone, then runs [then] (go to a place, open the next sheet). */
    fun close(then: () -> Unit = {}) = slideAway(then)
}

/** The sheet around what is drawn, for a part that leaves for another place wherever it stands; null outside one. */
internal val LocalPaiSheet = staticCompositionLocalOf<PaiSheetControl?> { null }

/**
 * A sheet from the bottom, always opened in full: up to most of the screen, its content scrolling, everything above
 * the keyboard. Groups inside it stand on the field colour by themselves. Messages of the app are drawn in it while it
 * is open.
 *
 * [footer] stays at the bottom, above the keyboard, while the content scrolls (the button that finishes the sheet).
 * [scrolls] is false for content that brings its own list; that list takes `Modifier.weight(1f, fill = false)`.
 * `sheet.close { … }` slides it away before something else opens. [title] and [actions] stand still above the content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaiSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    titleStyle: TextStyle = PaiType.title,
    subtitleStyle: TextStyle = PaiType.body2,
    actions: (@Composable RowScope.() -> Unit)? = null,
    footer: (@Composable (sheet: PaiSheetControl) -> Unit)? = null,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.(sheet: PaiSheetControl) -> Unit,
) {
    val colors = PaiColors.current
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val dismissed by rememberUpdatedState(onDismiss)
    val control =
        remember(state, scope) {
            PaiSheetControl { then ->
                scope.launch { state.hide() }.invokeOnCompletion {
                    if (!state.isVisible) {
                        dismissed()
                        then()
                    }
                }
            }
        }
    val board = LocalNoticeBoard.current
    val key = remember { Any() }
    DisposableEffect(board, key) {
        board?.opened(key)
        onDispose { board?.closed(key) }
    }
    val tallest = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.height * TALLEST).toDp() }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        shape = PaiShapes.sheet,
        containerColor = colors.card,
        contentColor = colors.on,
        scrimColor = colors.scrim,
        dragHandle = { Handle() },
        contentWindowInsets = { WindowInsets(0) },
    ) {
        CompositionLocalProvider(LocalPaiTone provides PaiTone.Field, LocalPaiSheet provides control) {
            Box(modifier) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = tallest)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                        ),
                ) {
                    if (title != null ||
                        actions != null
                    ) {
                        SheetTitle(title.orEmpty(), subtitle, titleStyle, subtitleStyle, actions)
                    }
                    Column(
                        Modifier
                            .weight(1f, fill = false)
                            .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier),
                    ) {
                        content(control)
                        if (scrolls) Spacer(Modifier.height(16.dp))
                    }
                    if (board != null) SheetNotice(board, key)
                    if (footer != null) {
                        Column(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                        ) {
                            footer(control)
                        }
                    }
                }
            }
        }
    }
}

/** The share of the window a sheet takes at most, so what is under it stays in sight. */
private const val TALLEST = 0.9f

@Composable
private fun Handle() {
    // A press on it closes the sheet, which is what a screen reader has to say.
    val close = stringResource(R.string.kit_close)
    Box(
        Modifier
            .semantics { contentDescription = close }
            .padding(
                top = 10.dp,
                bottom = 6.dp,
            ).size(36.dp, 4.dp)
            .background(PaiColors.current.outline, CircleShape),
    )
}

@Composable
private fun SheetTitle(
    title: String,
    subtitle: String?,
    titleStyle: TextStyle,
    subtitleStyle: TextStyle,
    actions: (@Composable RowScope.() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().padding(
            start = 20.dp,
            end =
                if (actions ==
                    null
                ) {
                    20.dp
                } else {
                    8.dp
                },
            top = 6.dp,
            bottom = 10.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = titleStyle,
                color = PaiColors.current.on,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) Text(subtitle, style = subtitleStyle, color = PaiColors.current.on2)
        }
        actions?.invoke(this)
    }
}

/** Asks before something that cannot be undone; whatever has an Undo is done at once instead. */
@Composable
fun PaiDialog(
    title: String,
    text: String,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmModifier: Modifier = Modifier,
    destructive: Boolean = true,
) {
    val colors = PaiColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(title, style = PaiType.title) },
        text = { Text(text, style = PaiType.body) },
        confirmButton = {
            PaiButton(
                confirm,
                onConfirm,
                confirmModifier,
                style = if (destructive) PaiButtonStyle.Danger else PaiButtonStyle.Filled,
            )
        },
        dismissButton = { PaiButton(dismiss, onDismiss, style = PaiButtonStyle.Text) },
        shape = PaiShapes.pill,
        containerColor = colors.card,
        titleContentColor = colors.on,
        textContentColor = colors.on2,
        tonalElevation = 0.dp,
    )
}
