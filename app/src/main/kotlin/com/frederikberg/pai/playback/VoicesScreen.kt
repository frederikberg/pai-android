package com.frederikberg.pai.playback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.playback.VoiceSampleState
import com.frederikberg.pai.kit.playback.VoicesState
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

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

@Composable
fun VoicesScreen(
    state: VoicesState,
    onPickVoice: (String?) -> Unit,
    onPickSpeed: (Double) -> Unit,
    onTry: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) = PaiScaffold(topBar = { PushedBar(stringResource(R.string.sessiontools_voices_title), onBack) }) { padding ->
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.sessiontools_voices_help),
            style = PaiType.body2,
            color = PaiColors.current.on2,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        val error = state.loadError
        when {
            state.voices != null && state.preferences != null -> Loaded(state, onPickVoice, onPickSpeed, onTry)
            error != null ->
                NoticeCard(
                    error,
                    Modifier.padding(horizontal = 16.dp),
                    action = NoticeAction(stringResource(R.string.sessiontools_voices_retry), onRetry),
                )
            else -> LoadingText()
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
    var picking by rememberSaveable { mutableStateOf(false) }
    val options = state.options
    val picked = state.pickedVoiceId
    val shown =
        picked?.let { id -> options.firstOrNull { it.voiceId == id }?.label }
            ?: stringResource(R.string.sessiontools_voices_default, state.defaultLabel)
    val problems =
        listOfNotNull(
            stringResource(R.string.sessiontools_voices_empty).takeIf { options.isEmpty() },
            state.sampleError,
            state.saveError,
        )
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PaiGroup {
            PaiRow(
                stringResource(R.string.sessiontools_voices_voice),
                Modifier.testTag(PlaybackTags.VOICE_PICKER),
                second = shown,
                opens = RowOpens.Place,
                onClick = { picking = true },
            )
        }
        PaiButton(
            stringResource(
                when (state.sample) {
                    VoiceSampleState.Idle -> R.string.sessiontools_voices_try
                    VoiceSampleState.Loading -> R.string.sessiontools_voices_loading
                    VoiceSampleState.Playing -> R.string.sessiontools_voices_stop
                },
            ),
            onTry,
            Modifier.testTag(PlaybackTags.VOICE_TRY),
            style = PaiButtonStyle.Tonal,
            icon = if (state.sample == VoiceSampleState.Playing) PaiIcons.stopFill else Sign.Listen.icon,
            enabled = state.effectiveVoiceId != null && state.sample != VoiceSampleState.Loading,
        )
        problems.forEach { NoticeCard(it) }
    }
    SectionLabel(stringResource(R.string.sessiontools_voices_speed))
    Speeds(state.preferences?.speed ?: 1.0, onPickSpeed, PlaybackTags.VOICE_SPEED)
    Text(
        stringResource(R.string.sessiontools_voices_speed_help),
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
    if (picking) VoicePicker(state, onPickVoice) { picking = false }
}

/** The model's voices with "Default (…)" first, under a heading per language once there are two. */
@Composable
private fun VoicePicker(
    state: VoicesState,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) = PaiSheet(onDismiss, title = stringResource(R.string.sessiontools_voices_voice)) { sheet ->
    val picked = state.pickedVoiceId
    val pick = { id: String? -> sheet.close { onPick(id) } }
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        PaiGroup {
            PaiRow(
                stringResource(R.string.sessiontools_voices_default, state.defaultLabel),
                trailing = { PaiRadio(picked == null) },
                onClick = { pick(null) },
            )
        }
        val groups = state.options.groupBy { it.group.orEmpty() }
        groups.forEach { (group, voices) ->
            SectionLabel(if (groups.size > 1) group else "", inset = 4.dp)
            PaiGroup {
                voices.forEach { voice ->
                    PaiRow(
                        voice.label,
                        trailing = { PaiRadio(picked == voice.voiceId) },
                        onClick = { pick(voice.voiceId) },
                    )
                }
            }
        }
    }
}
