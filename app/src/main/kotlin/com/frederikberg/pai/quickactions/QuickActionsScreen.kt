package com.frederikberg.pai.quickactions

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.quickactions.Placement
import com.frederikberg.pai.kit.quickactions.QuickItem
import com.frederikberg.pai.start.text
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiMenuScope
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PressMenu
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

object QuickActionsTags {
    const val MORE = "quick-more"
    const val EDIT = "quick-edit"
    const val MENU = "quick-menu"
    const val QS_ADD = "quick-qs-add"

    fun tile(key: String) = "quick-tile-$key"
}

/** What the tiles do when pressed. */
data class QuickActionsCallbacks(
    val onTap: (QuickItem) -> Unit,
    val onMove: (QuickItem, Placement) -> Unit,
    val onPin: (QuickItem, TileLook) -> Unit,
    val onEdit: () -> Unit,
    /** Null on an Android that cannot be asked to add a tile. */
    val onAddTiles: (() -> Unit)?,
    val onBack: () -> Unit,
)

/**
 * The tiles: the grid with "More" at its end, and the two other places of the phone an action can be put.
 * [grid] and [more] hold only what this person may use. [tileNames] are the Quick Settings tiles on offer.
 */
@Composable
fun QuickActionsScreen(
    grid: List<QuickItem>,
    more: List<QuickItem>,
    tileNames: String,
    callbacks: QuickActionsCallbacks,
    /** What the app behind a tile has to say right now, by the app's id. */
    lines: Map<String, StatusLine> = emptyMap(),
    /** All of [tileNames] already stand in Quick Settings. */
    tilesAdded: Boolean = false,
) {
    var showingMore by rememberSaveable { mutableStateOf(false) }
    PaiScaffold(
        topBar = {
            FirstScreenBar(stringResource(R.string.quickactions_title), onBack = callbacks.onBack) {
                // In the menu, so that the title keeps its room on a narrow phone.
                AppHeaderActions(
                    after = {
                        MoreButton(Modifier.testTag(QuickActionsTags.MENU)) {
                            Item(
                                stringResource(R.string.quickactions_edit),
                                R.drawable.ic_edit,
                                Modifier.testTag(QuickActionsTags.EDIT),
                                onClick = callbacks.onEdit,
                            )
                            ReportProblem()
                        }
                    },
                )
            }
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            TileGrid(grid, more.isNotEmpty(), callbacks, lines) { showingMore = true }
            if (grid.isEmpty() && more.isEmpty()) {
                Text(
                    stringResource(R.string.quickactions_nothing),
                    style = PaiType.body,
                    color = PaiColors.current.on2,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
            OnThePhone(tileNames, tilesAdded, callbacks.onAddTiles)
        }
    }
    if (showingMore) {
        PaiSheet(onDismiss = { showingMore = false }, title = stringResource(R.string.quickactions_more)) { sheet ->
            PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                more.forEach { item ->
                    val look = item.look()
                    PressMenu({ TileMenu(item, look, Placement.More, callbacks) }) { open ->
                        PaiRow(
                            title = AnnotatedString(look.title),
                            second = lines[item.appWithLine]?.text() ?: look.does?.let(::AnnotatedString),
                            leading = { IconSquare(look.icon, look.hue, size = 32.dp) },
                            modifier = Modifier.testTag(QuickActionsTags.tile(item.key)),
                            onLongClick = open,
                            onClick = { sheet.close { callbacks.onTap(item) } },
                        )
                    }
                }
            }
        }
    }
}

/** Three columns, two once the text is large; every tile of a row is as tall as the tallest. */
@Composable
private fun TileGrid(
    items: List<QuickItem>,
    hasMore: Boolean,
    callbacks: QuickActionsCallbacks,
    lines: Map<String, StatusLine>,
    onMore: () -> Unit,
) {
    val columns = if (isLargeText()) 2 else 3
    // Null stands for the More tile, always last.
    val tiles: List<QuickItem?> = items + if (hasMore) listOf(null) else emptyList()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(columns).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item ->
                    val cell = Modifier.weight(1f).fillMaxHeight()
                    if (item == null) {
                        MoreTile(onMore, cell)
                    } else {
                        val look = item.look()
                        PressMenu({ TileMenu(item, look, Placement.Grid, callbacks) }, cell) { open ->
                            Tile(
                                look,
                                lines[item.appWithLine]?.text() ?: look.does?.let(::AnnotatedString),
                                Modifier.fillMaxSize().testTag(QuickActionsTags.tile(item.key)),
                                onLongClick = open,
                                onClick = { callbacks.onTap(item) },
                            )
                        }
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun PaiMenuScope.TileMenu(
    item: QuickItem,
    look: TileLook,
    placement: Placement,
    callbacks: QuickActionsCallbacks,
) {
    val pinnable = item !is QuickItem.Action || item.action.link != null
    if (pinnable) {
        Item(stringResource(R.string.quickactions_add_home), R.drawable.ic_add_to_home_screen) {
            callbacks.onPin(item, look)
        }
    }
    if (placement == Placement.Grid) {
        Item(stringResource(R.string.quickactions_to_more), R.drawable.ic_more_horiz) {
            callbacks.onMove(item, Placement.More)
        }
    } else {
        Item(stringResource(R.string.quickactions_to_grid), R.drawable.ic_add) {
            callbacks.onMove(item, Placement.Grid)
        }
    }
    Item(stringResource(R.string.quickactions_hide), Sign.HideSession.icon) {
        callbacks.onMove(item, Placement.Hidden)
    }
}

@Composable
private fun Tile(
    look: TileLook,
    line: AnnotatedString?,
    modifier: Modifier,
    onLongClick: (() -> Unit)?,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(PaiShapes.tile)
            .background(PaiColors.current.card)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .heightIn(min = 112.dp)
            .padding(14.dp),
    ) {
        PaiIcon(look.icon, null, tint = look.tint(), size = 28.dp)
        Column(Modifier.padding(top = 12.dp)) {
            Text(look.title, style = PaiType.row.copy(fontWeight = FontWeight.SemiBold), color = PaiColors.current.on)
            line?.let { Text(it, style = PaiType.meta, color = PaiColors.current.on2) }
        }
    }
}

@Composable
private fun MoreTile(
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Tile(
        TileLook(
            stringResource(R.string.quickactions_more),
            does = null,
            R.drawable.ic_more_horiz,
            PaiHue.Grey,
            solid = false,
        ),
        line = null,
        modifier = modifier.testTag(QuickActionsTags.MORE),
        onLongClick = null,
        onClick = onClick,
    )
}

@Composable
private fun OnThePhone(
    tileNames: String,
    tilesAdded: Boolean,
    onAddTiles: (() -> Unit)?,
) {
    SectionLabel(stringResource(R.string.quickactions_phone_title), inset = 4.dp)
    PaiGroup {
        PaiRow(
            title = stringResource(R.string.quickactions_home_title),
            second = stringResource(R.string.quickactions_home_text),
            leading = { IconSquare(R.drawable.ic_add_to_home_screen, PaiHue.Blue, size = 32.dp) },
        )
        if (onAddTiles != null) {
            PaiRow(
                title = stringResource(R.string.quickactions_qs_title),
                second = tileNames,
                leading = { IconSquare(R.drawable.ic_toggle_on, PaiHue.Violet, size = 32.dp) },
                trailing = {
                    if (tilesAdded) {
                        Text(
                            stringResource(R.string.quickactions_qs_added),
                            style = PaiType.body2,
                            color = PaiColors.current.on2,
                        )
                    } else {
                        PaiButton(
                            stringResource(R.string.quickactions_qs_add),
                            onAddTiles,
                            Modifier.testTag(QuickActionsTags.QS_ADD),
                            PaiButtonStyle.Tonal,
                        )
                    }
                },
            )
        }
    }
}
