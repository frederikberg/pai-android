package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

/** One place of the navigation bar: [icon] while elsewhere, [selectedIcon] while there. */
@Immutable
data class NavigationItem(
    val id: String,
    val label: String,
    val icon: Int,
    val selectedIcon: Int,
    val badge: Int = 0,
)

/** Home and the person's first apps, one tap from each other. */
@Composable
fun PaiNavigationBar(
    items: List<NavigationItem>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    itemModifier: (String) -> Modifier = { Modifier },
) {
    val colors = PaiColors.current
    Row(
        modifier
            .fillMaxWidth()
            .background(colors.card)
            .hairlineAbove()
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.displayCutout)
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            ).heightIn(min = 64.dp)
            .padding(horizontal = 8.dp)
            .selectableGroup(),
    ) {
        items.forEach { item ->
            Place(item, item.id == selected, { onSelect(item.id) }, itemModifier(item.id).weight(1f))
        }
    }
}

@Composable
private fun Place(
    item: NavigationItem,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier,
) {
    val colors = PaiColors.current
    val presses = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            modifier
                .selectable(selected, presses, indication = null, role = Role.Tab, onClick = onSelect)
                .padding(top = 8.dp, bottom = 4.dp, start = 2.dp, end = 2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(60.dp, 32.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.accentContainer else colors.card)
                    .indication(presses, ripple()),
        ) {
            PaiIcon(
                if (selected) item.selectedIcon else item.icon,
                null,
                tint = if (selected) colors.onAccentContainer else colors.on2,
            )
            if (item.badge > 0) CountBadge(item.badge, Modifier.offset(x = 11.dp, y = (-7).dp))
        }
        val style = PaiType.meta.copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        // A long name in large text gives way down to the size it has at normal text, never below.
        val smallest = with(LocalDensity.current) { 12.dp.toSp() }
        BasicText(
            item.label,
            style = style.copy(color = if (selected) colors.on else colors.on2),
            maxLines = 1,
            autoSize =
                if (smallest.value < style.fontSize.value) {
                    TextAutoSize.StepBased(minFontSize = smallest, maxFontSize = style.fontSize)
                } else {
                    null
                },
        )
    }
}
