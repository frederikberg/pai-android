package com.frederikberg.pai.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.settings.AppOrderEdit
import com.frederikberg.pai.platform.ThemeChoice
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.ReorderHandle
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.hairlineAbove
import com.frederikberg.pai.ui.kit.rememberReorderState
import com.frederikberg.pai.ui.kit.reorderable
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

object AppearanceTags {
    fun theme(choice: ThemeChoice) = "appearance-theme-${choice.name}"

    fun app(appId: String) = "appearance-app-$appId"

    const val LINE = "appearance-line"
}

/**
 * Theme, which is this phone's own, and the order of the person's apps, which is the same on every device. The apps are
 * dragged by their handles, the line between the first ones and the rest with them; [onOrder] gets what stands there
 * once it is dropped. [arranged] is null until the person's settings have been read.
 */
@Composable
fun AppearancePage(
    theme: ThemeChoice,
    onTheme: (ThemeChoice) -> Unit,
    arranged: AppOrder.Arranged?,
    refusal: String?,
    onOrder: (List<String>) -> Unit,
    onBack: () -> Unit,
) {
    val stored = arranged?.let(AppOrderEdit::shown).orEmpty()
    // The dragged order, until the stored one says something new (the write, or its refusal).
    var sequence by remember(stored, refusal) { mutableStateOf(stored) }
    val list = rememberLazyListState()
    val reorder =
        rememberReorderState(
            list,
            canMove = { from, over -> AppOrderEdit.dragged(sequence, from as String, over as String) != null },
            onDropped = { if (sequence != stored) onOrder(sequence) },
        ) { from, over ->
            AppOrderEdit.dragged(sequence, from as String, over as String)?.let { sequence = it }
        }
    PaiScaffold(topBar = { PushedBar(stringResource(R.string.settings_appearance), onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            state = list,
            contentPadding = padding,
        ) {
            item(key = HEAD) {
                SectionLabel(stringResource(R.string.settings_theme), inset = 4.dp)
                PageIntro(stringResource(R.string.settings_theme_intro))
                ChipRow {
                    ThemeChoice.entries.forEach { choice ->
                        PaiChip(
                            stringResource(choice.label),
                            Modifier.testTag(AppearanceTags.theme(choice)),
                            selected = theme == choice,
                            onClick = { onTheme(choice) },
                        )
                    }
                }
            }
            if (sequence.isNotEmpty()) {
                item(key = ORDER_HEAD) {
                    SectionLabel(stringResource(R.string.settings_app_order), inset = 4.dp)
                    PageIntro(stringResource(R.string.settings_app_order_intro))
                }
                items(sequence, key = { it }) { id ->
                    val shape =
                        RoundedCornerShape(
                            topStart = if (id == sequence.first()) 20.dp else 0.dp,
                            topEnd = if (id == sequence.first()) 20.dp else 0.dp,
                            bottomStart = if (id == sequence.last()) 20.dp else 0.dp,
                            bottomEnd = if (id == sequence.last()) 20.dp else 0.dp,
                        )
                    val row =
                        Modifier
                            .reorderable(reorder, id)
                            .fillMaxWidth()
                            .clip(shape)
                            .background(PaiColors.current.card)
                            .hairlineAbove(id != sequence.first())
                            .heightIn(min = 56.dp)
                            .padding(start = 16.dp, end = 4.dp)
                    if (id == AppOrder.LINE) {
                        Row(row.testTag(AppearanceTags.LINE), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.settings_app_line),
                                style = PaiType.label,
                                color = PaiColors.current.accentText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                            )
                            ReorderHandle(reorder, id, stringResource(R.string.settings_app_line_name))
                        }
                    } else {
                        val tile = AppTile.of(id)
                        if (tile != null) {
                            val label = stringResource(tile.label)
                            Row(
                                row.testTag(AppearanceTags.app(id)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                IconSquare(tile.filledIcon, tile.hue, size = 32.dp)
                                Text(
                                    label,
                                    style = PaiType.row,
                                    color = PaiColors.current.on,
                                    modifier = Modifier.weight(1f),
                                )
                                ReorderHandle(reorder, id, label)
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val HEAD = "appearance-head"
private const val ORDER_HEAD = "appearance-order-head"
