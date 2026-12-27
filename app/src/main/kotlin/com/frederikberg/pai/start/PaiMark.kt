package com.frederikberg.pai.start

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R

/** The app's mark: the pie of its launcher icon, as large as [size]. */
@Composable
fun PaiMark(
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
) {
    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size)) {
        // The launcher layer keeps a margin for the launcher's mask, which there is none of here.
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * MARGIN))
    }
}

private const val MARGIN = 1.5f
