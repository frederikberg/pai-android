package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiHueColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/**
 * [Filled] is the one thing a screen is for; [Tonal] a weaker blue; [Soft] anything beside it; [Text] words alone;
 * [Danger] deletes or ends something.
 */
enum class PaiButtonStyle { Filled, Tonal, Soft, Text, Danger }

/** A button: at least 48 dp high, a pill whose corners tighten while it is pressed. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PaiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PaiButtonStyle = PaiButtonStyle.Filled,
    icon: Int? = null,
    enabled: Boolean = true,
    textStyle: TextStyle = PaiType.button,
) {
    val colors = PaiColors.current
    val (fill, ink) =
        when (style) {
            PaiButtonStyle.Filled -> colors.accent to colors.onAccent
            PaiButtonStyle.Tonal -> colors.accentContainer to colors.onAccentContainer
            PaiButtonStyle.Soft -> colors.field to colors.on
            PaiButtonStyle.Text -> Color.Transparent to colors.accentText
            PaiButtonStyle.Danger -> colors.red.container to colors.red.text
        }
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(CircleShape, RoundedCornerShape(16.dp)),
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = fill,
                contentColor = ink,
                disabledContainerColor = if (style == PaiButtonStyle.Text) Color.Transparent else colors.field,
                disabledContentColor = colors.on3,
            ),
        elevation = null,
        contentPadding =
            PaddingValues(horizontal = if (style == PaiButtonStyle.Text) 12.dp else 22.dp, vertical = 10.dp),
    ) {
        if (icon != null) {
            PaiIcon(icon, null, size = 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = textStyle, textAlign = TextAlign.Center)
    }
}

/**
 * A button that is an icon alone, 48 dp to touch. Only back, close, search, notifications, more, apps, add, microphone
 * and send stand without a word; everything else is a [PaiButton] or a row.
 */
@Composable
fun PaiIconButton(
    icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    tint: Color = PaiColors.current.on,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(48.dp)
                .clip(CircleShape)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onLongClick = onLongClick,
                    onClick = onClick,
                ).semantics { contentDescription = description },
    ) {
        PaiIcon(icon, null, tint = if (enabled) tint else PaiColors.current.outline)
        if (badge > 0) CountBadge(badge, Modifier.align(Alignment.Center).offset(x = 10.dp, y = (-9).dp))
    }
}

/** A round filled button with an icon: send, the microphone on Home. */
@Composable
fun PaiCircleButton(
    icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    fill: Color = PaiColors.current.accent,
    tint: Color = PaiColors.current.onAccent,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = PaiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .minimumInteractiveComponentSize()
                .size(size)
                .clip(CircleShape)
                .background(if (enabled) fill else colors.field)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.Button,
                    onLongClick = onLongClick,
                    onClick = onClick,
                ).semantics { contentDescription = description },
    ) { PaiIcon(icon, null, tint = if (enabled) tint else colors.on3) }
}

/**
 * The floating button for the one thing a list creates: a plain plus, or an icon with its word ([text]). At large text
 * the word would cover half a row, and the icon stands alone.
 */
@Composable
fun PaiFab(
    icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    val colors = PaiColors.current
    val word = text.takeUnless { isLargeText() }
    val shape = RoundedCornerShape(if (word == null) 20.dp else 18.dp)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        modifier =
            modifier
                .softShadow(shape)
                .clip(shape)
                .background(colors.accent)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = if (word == null) 60.dp else 56.dp)
                .widthIn(min = 60.dp)
                .padding(horizontal = if (word == null) 0.dp else 18.dp)
                .semantics { if (word == null) contentDescription = description },
    ) {
        PaiIcon(icon, null, tint = colors.onAccent, size = if (word == null) 28.dp else 24.dp)
        if (word != null) Text(word, style = PaiType.button, color = colors.onAccent)
    }
}

/** The one shadow of the app, under the floating button and the Ask pill. */
internal fun Modifier.softShadow(shape: RoundedCornerShape): Modifier =
    shadow(8.dp, shape, clip = false, ambientColor = SHADOW, spotColor = SHADOW)

private val SHADOW = Color(0x590F172A)

/**
 * A small filled label. With [onClick] it is a control (a filter, one of a few choices, with [selected] filled blue);
 * without, it only says something. [dropdown] draws the arrow of a chip that opens a list, [onRemove] an X that takes
 * the chip away.
 */
@Composable
fun PaiChip(
    text: String,
    modifier: Modifier = Modifier,
    icon: Int? = null,
    hue: PaiHue? = null,
    /** Colours that are none of the app's own hues: those a person gave a tag. */
    ownColors: PaiHueColors? = null,
    selected: Boolean = false,
    count: Int? = null,
    dropdown: Boolean = false,
    onRemove: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = PaiColors.current
    val (fill, ink) =
        when {
            selected -> colors.accentContainer to colors.onAccentContainer
            ownColors != null -> ownColors.container to ownColors.text
            hue != null -> colors.hue(hue).let { it.container to it.text }
            LocalInField.current -> colors.card to colors.on
            else -> colors.field to colors.on
        }
    val touch = if (onClick != null || onRemove != null) Modifier.minimumInteractiveComponentSize() else Modifier
    val press =
        if (onClick != null) {
            Modifier
                .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
                .semantics { this.selected = selected }
        } else {
            Modifier
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier =
            modifier
                .then(touch)
                .clip(PaiShapes.chip)
                .background(fill)
                .then(press)
                .heightIn(min = 32.dp)
                .padding(
                    start = 12.dp,
                    end =
                        if (onRemove != null ||
                            dropdown
                        ) {
                            6.dp
                        } else {
                            12.dp
                        },
                    top = 4.dp,
                    bottom = 4.dp,
                ),
    ) {
        if (icon != null) PaiIcon(icon, null, tint = ink, size = 17.dp)
        Text(text, style = PaiType.chip, color = ink, modifier = Modifier.weight(1f, fill = false))
        if (count != null) Text(count.toString(), style = PaiType.chip, color = if (selected) ink else colors.on2)
        if (dropdown) PaiIcon(PaiIcons.arrowDropDown, null, tint = ink, size = 20.dp)
        if (onRemove != null) {
            Box(
                Modifier.size(24.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) { PaiIcon(PaiIcons.close, stringResource(R.string.kit_remove, text), tint = ink, size = 16.dp) }
        }
    }
}

/** Chips beside each other, wrapping to as many lines as they need: filters, or a choice of a few values. */
@Composable
fun ChipRow(
    modifier: Modifier = Modifier,
    content: @Composable FlowRowScope.() -> Unit,
) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** A tag of a thing, in its own colour. It is never pressed; a tag that is chosen or removed is a [PaiChip]. */
@Composable
fun Tag(
    text: String,
    colors: PaiHueColors,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = PaiType.meta.copy(fontWeight = FontWeight.SemiBold),
        color = colors.text,
        modifier =
            modifier
                .clip(PaiShapes.tag)
                .background(colors.container)
                .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** An app's or a setting's icon in its tinted square: 40 dp on a tile, 32 dp in a row. */
@Composable
fun IconSquare(
    icon: Int,
    hue: PaiHue,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val tokens = PaiColors.current
    val colors = tokens.hue(hue)
    // The grey square is the field colour, which it may stand on.
    val container =
        if (hue == PaiHue.Grey && LocalPaiTone.current == PaiTone.Field) tokens.fieldHigh else colors.container
    IconSquare(icon, colors.copy(container = container), modifier, size)
}

/** The same square in colours already resolved, so a sign draws in its own hue's, not a literal's. */
@Composable
fun IconSquare(
    icon: Int,
    colors: PaiHueColors,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.32f))
                .background(colors.container),
    ) { PaiIcon(icon, null, tint = colors.text, size = size * 0.6f) }
}

/** A session's or a step's state as a dot. What it means is said in words beside it, so it is silent by itself. */
@Composable
fun StateDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 9.dp,
) {
    Box(modifier.size(size).background(color, CircleShape))
}

/**
 * A working session: a still ring, three quarters closed, in the place of the dot. It is drawn a little over the dot's
 * size, because an open shape reads smaller than a filled one; the room it takes is the dot's.
 */
@Composable
fun StateRing(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 9.dp,
) {
    Canvas(modifier.size(size)) {
        val across = this.size.width * 1.35f
        val width = across / 5
        val corner = (this.size.width - across + width) / 2
        drawArc(
            color,
            startAngle = -90f,
            sweepAngle = 270f,
            useCenter = false,
            topLeft = Offset(corner, corner),
            size = Size(across - width, across - width),
            style = Stroke(width, cap = StrokeCap.Round),
        )
    }
}

/** How many wait: the red number on the bell and on an app. */
@Composable
fun CountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .clip(CircleShape)
                // White on the lighter red of dark mode would be too faint to read.
                .background(if (colors.isDark) BADGE_DARK else colors.red.solid)
                .heightIn(min = 16.dp)
                .widthIn(min = 16.dp)
                .padding(horizontal = 4.dp)
                .clearAndSetSemantics { },
    ) {
        Text(
            if (count > MAX_BADGE) "$MAX_BADGE+" else count.toString(),
            style = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold),
            color = Color.White,
        )
    }
}

private const val MAX_BADGE = 99
private val BADGE_DARK = Color(0xFFDC2626)

/** A row with a switch at its end; the whole row turns it. */
@Composable
fun PaiSwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    second: String? = null,
    enabled: Boolean = true,
) {
    PaiRow(
        title = title,
        leading = leading,
        second = second,
        trailing = { PaiSwitch(checked, null, enabled = enabled) },
        titleStyle = if (enabled) PaiType.row else PaiType.row.copy(color = PaiColors.current.on3),
        titleLines = 3,
        secondLines = 4,
        modifier =
            modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
    )
}

/** The switch alone; [onChange] is null inside a row that turns it itself. */
@Composable
fun PaiSwitch(
    checked: Boolean,
    onChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = PaiColors.current
    Switch(
        checked,
        onChange,
        modifier,
        enabled = enabled,
        colors =
            SwitchDefaults.colors(
                checkedThumbColor = colors.onAccent,
                checkedTrackColor = colors.accent,
                checkedBorderColor = Color.Transparent,
                uncheckedThumbColor = colors.on3,
                uncheckedTrackColor = colors.fieldHigh,
                uncheckedBorderColor = Color.Transparent,
            ),
    )
}

/** The ring of one choice among several; the row around it is what is pressed. */
@Composable
fun PaiRadio(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(22.dp)
                .border(2.dp, if (selected) colors.accentText else colors.on3, CircleShape),
    ) { if (selected) Box(Modifier.size(11.dp).background(colors.accentText, CircleShape)) }
}

/** One of a few actions drawn as a square with its icon over its word. */
data class ActionTile(
    val icon: Int,
    val text: String,
    val onClick: () -> Unit,
    val modifier: Modifier = Modifier,
)

/** A row of equal squares, two to a row once the text is large: what is done most with a thing, over its other actions. */
@Composable
fun ActionTiles(
    tiles: List<ActionTile>,
    modifier: Modifier = Modifier,
) {
    val perRow = if (isLargeText()) 2 else tiles.size.coerceAtMost(4)
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = perRow,
    ) {
        tiles.forEach { tile ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                modifier =
                    tile.modifier
                        .weight(1f)
                        .clip(PaiShapes.field)
                        .background(LocalPaiTone.current.color())
                        .clickable(role = Role.Button, onClick = tile.onClick)
                        .heightIn(min = 70.dp)
                        .padding(horizontal = 6.dp, vertical = 12.dp),
            ) {
                PaiIcon(tile.icon, null, tint = PaiColors.current.on)
                Text(tile.text, style = PaiType.meta, color = PaiColors.current.on, textAlign = TextAlign.Center)
            }
        }
    }
}
