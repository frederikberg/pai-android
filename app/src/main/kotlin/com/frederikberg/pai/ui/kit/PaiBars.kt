package com.frederikberg.pai.ui.kit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlin.math.roundToInt

/**
 * How far a first screen's large title is scrolled away. The title moves with the list below it and comes back when
 * the list is at its top again; a bar without a large title takes nothing off the scroll.
 */
@Stable
internal class BarCollapse(
    offset: Float = 0f,
) : NestedScrollConnection {
    var offset by mutableFloatStateOf(offset)
        private set

    /** The height of the large title; 0 while the screen's bar has none. */
    var height by mutableFloatStateOf(0f)
        private set

    val isCollapsed: Boolean get() = height > 0f && offset <= -height * SMALL_TITLE_FROM

    fun measured(height: Float) {
        this.height = height
        if (offset < -height) offset = -height
    }

    override fun onPreScroll(
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (available.y < 0) move(available.y) else Offset.Zero

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset = if (available.y > 0) move(available.y) else Offset.Zero

    /** The title's share of a scroll towards the top alone, for a place nearer to the list than the whole screen. */
    val expandingOnly =
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = this@BarCollapse.onPostScroll(consumed, available, source)
        }

    private fun move(by: Float): Offset {
        val before = offset
        offset = (offset + by).coerceIn(-height, 0f)
        return Offset(0f, offset - before)
    }

    companion object {
        private const val SMALL_TITLE_FROM = 0.7f
        val Saver = Saver<BarCollapse, Float>(save = { it.offset }, restore = { BarCollapse(it) })
    }
}

@Composable
internal fun rememberBarCollapse(): BarCollapse = rememberSaveable(saver = BarCollapse.Saver) { BarCollapse() }

internal val LocalBarCollapse = compositionLocalOf<BarCollapse?> { null }

private val barInsets
    @Composable get() =
        WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)

/**
 * The bar of a first screen: a row of [actions], and under it the [title] in the display style, which scrolls away
 * into the bar with the list. [onTitle] makes the title, large or small, open something and draws the arrow that says
 * so; [count] stands at the large title's right end.
 *
 * [onBack] is drawn only where the navigation bar is not: an app shown in it is a place, not a page one leaves.
 */
@Composable
fun FirstScreenBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    onTitle: (() -> Unit)? = null,
    count: String? = null,
    subtitle: String? = null,
    /** The title is somebody's words, not the app's. */
    written: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = PaiColors.current
    val collapse = LocalBarCollapse.current
    val header = LocalAppHeader.current
    val small by animateFloatAsState(if (collapse?.isCollapsed == true) 1f else 0f, label = "small title")
    Column(modifier.fillMaxWidth().background(colors.bg).windowInsetsPadding(barInsets)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val back = onBack?.takeIf { header?.navigationBar != true }
            if (back != null) BackButton(back)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier =
                    Modifier
                        .weight(1f)
                        .graphicsLayer { alpha = small }
                        .then(
                            // The large title is the one that counts until this one stands in for it.
                            if (onTitle != null && collapse?.isCollapsed == true) {
                                Modifier.clickable(role = Role.Button, onClick = onTitle)
                            } else {
                                Modifier.clearAndSetSemantics { }
                            },
                        ).heightIn(min = 48.dp)
                        .padding(start = if (back != null) 4.dp else 12.dp),
            ) {
                Text(
                    title,
                    style = PaiType.title,
                    color = colors.on,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onTitle != null) PaiIcon(PaiIcons.arrowDropDown, null, tint = colors.on2)
            }
            actions()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        collapse?.measured(placeable.height.toFloat())
                        val offset = collapse?.offset?.roundToInt() ?: 0
                        layout(placeable.width, (placeable.height + offset).coerceAtLeast(0)) {
                            placeable.place(0, offset)
                        }
                    }.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
        ) {
            if (leadingIcon != null) {
                leadingIcon()
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier =
                        if (onTitle != null) {
                            Modifier.clickable(role = Role.Button, onClick = onTitle)
                        } else {
                            Modifier
                        },
                ) {
                    Text(
                        title,
                        style = if (written) PaiType.display.written else PaiType.display,
                        color = colors.on,
                        modifier = Modifier.weight(1f, fill = false).semantics { heading() },
                    )
                    if (onTitle != null) PaiIcon(PaiIcons.arrowDropDown, null, tint = colors.on2, size = 26.dp)
                }
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = PaiType.body2,
                        color = colors.on2,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            if (count != null) {
                Text(
                    count,
                    style = PaiType.title.copy(fontWeight = FontWeight.Medium),
                    color = colors.on3,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
        }
        header?.serviceNotice?.let { NoticeStrip(it) }
    }
}

/** The bar of a page one goes back from. [close] draws an X instead of the arrow, for a page that is filled in and sent. */
@Composable
fun PushedBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    close: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    PushedBar(onBack, modifier, close, actions) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                title,
                style = PaiType.title,
                color = PaiColors.current.on,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() },
            )
            if (subtitle != null) Text(subtitle, style = PaiType.meta, color = PaiColors.current.on2)
        }
    }
}

/** The same bar with [title] drawn by the screen (a conversation's name with its state under it, a search field). */
@Composable
fun PushedBar(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    close: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    title: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .fillMaxWidth()
                .background(PaiColors.current.bg)
                .windowInsetsPadding(barInsets)
                .heightIn(min = 64.dp)
                .padding(horizontal = 4.dp),
    ) {
        if (close) {
            PaiIconButton(PaiIcons.close, stringResource(R.string.kit_close), onBack)
        } else {
            BackButton(onBack)
        }
        Box(Modifier.weight(1f).padding(start = 4.dp)) { title() }
        actions()
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    PaiIconButton(PaiIcons.arrowBack, stringResource(R.string.back), onBack)
}
