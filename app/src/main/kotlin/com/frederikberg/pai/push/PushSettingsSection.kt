package com.frederikberg.pai.push

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection

/** This phone's notifications, as a section of the Notifications settings page. Draws nothing. */
@Composable
fun PushSettingsSection(
    graph: AppGraph,
    connection: Connection,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}
