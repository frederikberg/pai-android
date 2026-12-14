package com.frederikberg.pai.playback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.playback.VoiceSampleState
import com.frederikberg.pai.kit.playback.VoicesState
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.theme.PaiColors

/** The category of the settings pages this page answers to: the server's registry groups the read-aloud voice and speed under it. */
const val VOICES_CATEGORY = "voices"

/** The settings page for the voice and speed replies are read aloud with. */
@Composable
fun VoicesRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val controller = remember(connection) { graph.playback(connection) }
    val voices = controller.voices
    LaunchedEffect(voices) { voices.load() }
    DisposableEffect(voices) { onDispose { voices.stopSample() } }
    val state by voices.state.collectAsState()
    VoicesScreen(
        state = state,
        onPickVoice = voices::pickVoice,
        onPickSpeed = controller::setSpeed,
        // A reply in hand would talk over the sample.
        onTry = {
            controller.pause()
            voices.tryVoice()
        },
        onRetry = voices::load,
        onBack = onBack,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicesScreen(
    state: VoicesState,
    onPickVoice: (String?) -> Unit,
    onPickSpeed: (Double) -> Unit,
    onTry: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sessiontools_voices_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.sessiontools_voices_read_aloud),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(stringResource(R.string.sessiontools_voices_help), style = MaterialTheme.typography.bodyMedium)
            val loaded = state.voices != null && state.preferences != null
            val error = state.loadError
            when {
                loaded -> Loaded(state, onPickVoice, onPickSpeed, onTry)
                error != null -> {
                    Text(error, color = PaiColors.roles.warn)
                    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.sessiontools_voices_retry)) }
                }
                else ->
                    Text(
                        stringResource(R.string.sessiontools_voices_loading),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
            }
        }
    }
}

@Composable
private fun Loaded(
    state: VoicesState,
    onPickVoice: (String?) -> Unit,
    onPickSpeed: (Double) -> Unit,
    onTry: () -> Unit,
) {
    val options = state.options
    Text(stringResource(R.string.sessiontools_voices_voice), style = MaterialTheme.typography.labelLarge)
    VoicePicker(state, onPickVoice)
    if (options.isEmpty()) {
        Text(stringResource(R.string.sessiontools_voices_empty), color = PaiColors.roles.warn)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = onTry,
            enabled = state.effectiveVoiceId != null && state.sample != VoiceSampleState.Loading,
            modifier = Modifier.testTag(PlaybackTags.VOICE_TRY),
        ) {
            Text(
                stringResource(
                    when (state.sample) {
                        VoiceSampleState.Idle -> R.string.sessiontools_voices_try
                        VoiceSampleState.Loading -> R.string.sessiontools_voices_loading
                        VoiceSampleState.Playing -> R.string.sessiontools_voices_stop
                    },
                ),
            )
        }
    }
    state.sampleError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = PaiColors.roles.warn) }
    state.saveError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = PaiColors.roles.warn) }
    Text(stringResource(R.string.sessiontools_voices_speed), style = MaterialTheme.typography.labelLarge)
    Speeds(state.preferences?.speed ?: 1.0, onPickSpeed, PlaybackTags.VOICE_SPEED)
    Text(
        stringResource(R.string.sessiontools_voices_speed_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** The model's voices with "Default (…)" first, under a heading per language once there are two. */
@Composable
private fun VoicePicker(
    state: VoicesState,
    onPick: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val picked = state.pickedVoiceId
    val options = state.options
    val shown =
        picked?.let { id -> options.firstOrNull { it.voiceId == id }?.label }
            ?: stringResource(R.string.sessiontools_voices_default, state.defaultLabel)
    Column {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth().testTag(PlaybackTags.VOICE_PICKER),
        ) {
            Text(shown, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.sessiontools_voices_default, state.defaultLabel)) },
                onClick = {
                    open = false
                    onPick(null)
                },
            )
            val groups = options.groupBy { it.group.orEmpty() }
            groups.forEach { (group, voices) ->
                if (groups.size > 1 && group.isNotEmpty()) {
                    Text(
                        group,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                voices.forEach { voice ->
                    DropdownMenuItem(
                        text = { Text(voice.label) },
                        onClick = {
                            open = false
                            onPick(voice.voiceId)
                        },
                    )
                }
            }
        }
    }
}
