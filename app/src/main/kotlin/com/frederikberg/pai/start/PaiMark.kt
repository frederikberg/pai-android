package com.frederikberg.pai.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.theme.PaiColors

/** The app's mark as its launcher icon draws it. */
@Composable
fun PaiMark(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(PaiColors.current.accent),
    ) { PaiIcon(PaiIcons.autoAwesomeFill, null, tint = PaiColors.current.onAccent, size = size * 0.58f) }
}
