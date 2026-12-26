package com.frederikberg.pai.ui.kit

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.theme.PaiColors

/**
 * The frame of every screen: edge to edge, the insets taken off once, the keyboard included. No screen touches an
 * inset itself.
 *
 * [content] is laid out below the bar and above [bottomBar], or above the keyboard while it is open. The padding it is
 * given is what is left to leave free at the bottom (the gesture bar, the floating button): a list takes it as
 * `contentPadding`, so its rows scroll through under both; anything else takes it as `Modifier.padding`.
 *
 * [bottomBar] (a composer, an add line) sits on the keyboard while it is open and on the gesture bar otherwise.
 */
@Composable
fun PaiScaffold(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    bottomBar: (@Composable () -> Unit)? = null,
    fab: (@Composable () -> Unit)? = null,
    /** False where the content itself says what the strip of [NoticeBoard.strips] would. */
    showsStrip: Boolean = true,
    containerColor: Color = PaiColors.current.bg,
    content: @Composable (PaddingValues) -> Unit,
) {
    val collapse = rememberBarCollapse()
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val keyboardOpen by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    val board = LocalNoticeBoard.current
    DisposableEffect(board) {
        board?.let { it.stripPlaces++ }
        onDispose { board?.let { it.stripPlaces-- } }
    }
    CompositionLocalProvider(LocalBarCollapse provides collapse) {
        Scaffold(
            modifier = modifier.nestedScroll(collapse),
            topBar = {
                Column {
                    topBar()
                    val strips =
                        board
                            ?.strips
                            .orEmpty()
                            .takeIf { showsStrip }
                            .orEmpty()
                    strips.forEach { it() }
                    if (strips.isNotEmpty()) Spacer(Modifier.height(8.dp))
                }
            },
            bottomBar = {
                if (bottomBar != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .keepsNoticesAbove()
                            .background(containerColor)
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                            ),
                    ) { bottomBar() }
                }
            },
            floatingActionButton = { if (fab != null) AboveNotices(fab) },
            containerColor = containerColor,
            contentColor = PaiColors.current.on,
            contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout),
        ) { bars ->
            val direction = LocalLayoutDirection.current
            val bottom = bars.calculateBottomPadding()
            val taken =
                PaddingValues(
                    start = bars.calculateStartPadding(direction),
                    top = bars.calculateTopPadding(),
                    end = bars.calculateEndPadding(direction),
                    bottom = if (bottomBar != null) bottom else 0.dp,
                )
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(taken)
                    .consumeWindowInsets(taken)
                    .then(if (bottomBar == null) Modifier.imePadding() else Modifier),
            ) {
                val free = if (bottomBar != null || keyboardOpen) 0.dp else bottom
                content(PaddingValues(bottom = free + if (fab != null) FAB_ROOM else 16.dp))
            }
        }
    }
}

/** What a floating button covers at the end of a list: its height and the gaps around it. */
private val FAB_ROOM = 92.dp

/** The floating button, moved up while a message is on screen. */
@Composable
private fun AboveNotices(fab: @Composable () -> Unit) {
    val board = LocalNoticeBoard.current
    val lift by animateIntAsState(board?.messageHeight ?: 0, label = "fab above message")
    Box(Modifier.offset { IntOffset(0, -lift) }) { fab() }
}
