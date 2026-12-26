package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlin.math.max

/**
 * Where the app's one line of words ("Deleted, Undo") is drawn. There is one message at a time for the whole app; it
 * sits above whatever is at the bottom of the screen in front, and inside the sheet that is open, so it never covers a
 * control and is never under one. [PaiScaffold], [PaiSheet] and the navigation bar report to it by themselves.
 */
@Stable
class NoticeBoard {
    val host = SnackbarHostState()

    /** How far up from the window's bottom edge each bar at the bottom reaches, in pixels. */
    private val obstacles = mutableStateMapOf<Any, Int>()
    private val sheets = mutableStateListOf<Any>()

    /** The height of the message on screen, 0 while there is none; a floating button moves up by it. */
    var messageHeight by mutableIntStateOf(0)
        internal set

    private val stripSlots = mutableStateMapOf<Int, @Composable () -> Unit>()

    /** What every screen shows under its bar for as long as it lasts (a ringing alarm, a running recording), the lowest slot first. */
    val strips: List<@Composable () -> Unit> get() = stripSlots.entries.sortedBy { it.key }.map { it.value }

    /** Puts [strip] in [slot], or clears the slot where it is null; a lower slot is drawn higher. */
    fun setStrip(
        slot: Int,
        strip: (@Composable () -> Unit)?,
    ) {
        if (strip == null) stripSlots.remove(slot) else stripSlots[slot] = strip
    }

    /** Whether a screen in front gives the strips their place; without one they have to be drawn over the screen. */
    val stripHasPlace: Boolean get() = stripPlaces > 0
    internal var stripPlaces by mutableIntStateOf(0)

    internal val clearance: Int get() = obstacles.values.maxOrNull() ?: 0

    internal fun isInFront(sheet: Any?): Boolean = sheets.lastOrNull() == sheet

    internal fun report(
        owner: Any,
        height: Int,
    ) {
        if (obstacles[owner] != height) obstacles[owner] = height
    }

    internal fun withdraw(owner: Any) {
        obstacles.remove(owner)
    }

    companion object {
        /** A ringing alarm's strip, above any other. */
        const val ALARM_SLOT = 0

        /** The strip of a recording running into a session the person is not looking at. */
        const val RECORDING_SLOT = 1
    }

    internal fun opened(sheet: Any) {
        sheets.add(sheet)
    }

    internal fun closed(sheet: Any) {
        sheets.remove(sheet)
    }
}

/** Null where no app surrounds the screen (a test of one screen). */
val LocalNoticeBoard = staticCompositionLocalOf<NoticeBoard?> { null }

/** Marks what this modifies as standing at the bottom of the window: messages are drawn above it. */
@Composable
internal fun Modifier.keepsNoticesAbove(): Modifier {
    val board = LocalNoticeBoard.current ?: return this
    val owner = remember { Any() }
    DisposableEffect(board, owner) { onDispose { board.withdraw(owner) } }
    return onGloballyPositioned { bar ->
        board.report(owner, (bar.findRootCoordinates().size.height - bar.positionInRoot().y).toInt())
    }
}

/** Draws the message of [board] at the bottom of the window, above the keyboard and the bars, while no sheet is open. */
@Composable
fun PaiSnackbarHost(
    board: NoticeBoard,
    modifier: Modifier = Modifier,
) {
    if (!board.isInFront(null)) return
    val safe = WindowInsets.safeDrawing
    SnackbarHost(
        board.host,
        modifier
            .layout { measurable, constraints ->
                val bottom = max(safe.getBottom(this), board.clearance)
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height + bottom) { placeable.place(0, 0) }
            },
    ) { data -> PaiSnackbar(data, Modifier.onSizeChanged { board.messageHeight = it.height }) }
    ForgetHeightAfter(board)
}

@Composable
private fun ForgetHeightAfter(board: NoticeBoard) {
    val shown = board.host.currentSnackbarData != null
    LaunchedEffect(shown) { if (!shown) board.messageHeight = 0 }
    DisposableEffect(board) { onDispose { board.messageHeight = 0 } }
}

/** The same message as a part of [sheet], the front one, between its content and what stands at its bottom. */
@Composable
internal fun SheetNotice(
    board: NoticeBoard,
    sheet: Any,
) {
    if (!board.isInFront(sheet)) return
    SnackbarHost(board.host) { data -> PaiSnackbar(data, Modifier.onSizeChanged { board.messageHeight = it.height }) }
    ForgetHeightAfter(board)
}

@Composable
private fun PaiSnackbar(
    data: SnackbarData,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.on)
                .heightIn(min = 52.dp)
                .padding(start = 16.dp, end = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(
            data.visuals.message,
            style = PaiType.body2,
            color = colors.bg,
            modifier = Modifier.weight(1f).padding(vertical = 12.dp),
        )
        data.visuals.actionLabel?.let { label ->
            Text(
                label,
                style = PaiType.label.copy(fontWeight = FontWeight.Bold),
                color = colors.bg,
                modifier =
                    Modifier
                        .padding(start = 12.dp, top = 6.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.bg.copy(alpha = 0.18f))
                        .clickable(role = Role.Button, onClick = data::performAction)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}
