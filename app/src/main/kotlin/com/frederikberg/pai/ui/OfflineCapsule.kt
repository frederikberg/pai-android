package com.frederikberg.pai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

/**
 * Says a screen is not live: offline, the server unreachable, or a saved copy on screen. It takes no
 * taps, so it can sit over content that still must.
 */
@Composable
fun OfflineCapsule(
    notice: OfflineNotice,
    modifier: Modifier = Modifier,
) {
    val amber = PaiColors.current.amber
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .clip(PaiShapes.field)
                .background(amber.container)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        PaiIcon(PaiIcons.wifiOff, null, tint = amber.text, size = 18.dp)
        Text(notice.text, style = PaiType.label, color = amber.text)
    }
}
