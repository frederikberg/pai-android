package com.frederikberg.pai.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.ui.OfflineCapsule

object StartTags {
    const val NOTIFICATIONS = "start-notifications"
    const val SETTINGS = "start-settings"

    fun tile(id: String) = "start-tile-$id"
}

/** The apps in the person's order, the unread count, and whether the server is reachable. */
data class StartUiState(
    val tiles: List<AppTile>,
    val unread: Int = 0,
    val notice: OfflineNotice? = null,
)

/** The apps this person may open, three to a row, with the notification centre and settings in the top bar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartScreen(
    state: StartUiState,
    onOpen: (AppTile) -> Unit,
    onNotifications: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onNotifications, modifier = Modifier.testTag(StartTags.NOTIFICATIONS)) {
                        BadgedBox(badge = { if (state.unread > 0) Badge { Text(state.unread.toString()) } }) {
                            Icon(
                                Icons.Default.Notifications,
                                contentDescription = stringResource(R.string.start_notifications),
                            )
                        }
                    }
                    IconButton(onClick = onSettings, modifier = Modifier.testTag(StartTags.SETTINGS)) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.start_settings))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                state.tiles.chunked(COLUMNS).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { tile -> Tile(tile, onOpen, Modifier.weight(1f)) }
                        repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            state.notice?.let {
                OfflineCapsule(it, Modifier.align(Alignment.BottomCenter).padding(16.dp))
            }
        }
    }
}

private const val COLUMNS = 3

@Composable
private fun Tile(
    tile: AppTile,
    onOpen: (AppTile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(tile.label)
    Surface(
        onClick = { onOpen(tile) },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier.aspectRatio(1f).testTag(StartTags.tile(tile.id)),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label.take(1),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
