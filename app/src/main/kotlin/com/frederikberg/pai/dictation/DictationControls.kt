package com.frederikberg.pai.dictation

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.dictation.DictationPhase
import com.frederikberg.pai.kit.dictation.DictationState
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.theme.PaiColors

object DictationTags {
    const val MIC = "dictation-mic"
    const val MUTE = "dictation-mute"
    const val STATUS = "dictation-status"
}

/** What a composer shows of dictation: a line above the field, the microphone beside it, and mute in Send's place. */
class ComposerDictation(
    /** True while a take writes into this composer or is finishing there: Send waits for its words. */
    val ownsDraft: Boolean,
    val status: @Composable () -> Unit,
    val microphone: @Composable () -> Unit,
    /** Shown instead of Send while this composer's take records; null otherwise. */
    val replacesSend: (@Composable () -> Unit)?,
)

/**
 * Dictation for the composer of [draftKey]: the microphone asks for its permission on first use and starts a
 * take with what the field holds ([fieldText]); a take running in another composer leaves this one's
 * microphone unavailable, since there is one microphone.
 */
@Composable
fun composerDictation(
    graph: AppGraph,
    connection: Connection,
    draftKey: String,
    fieldText: () -> String,
): ComposerDictation {
    val dictation = graph.dictation(connection)
    val state by dictation.state.collectAsState()
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                dictation.start(draftKey, fieldText())
            } else {
                graph.notices.show(graph.appContext.getString(R.string.sessiontools_dictation_permission_denied))
            }
        }
    return composerDictationOf(
        state = state,
        draftKey = draftKey,
        onStart = {
            if (MicrophoneCapture(graph.appContext).hasPermission) {
                dictation.start(draftKey, fieldText())
            } else {
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        onStop = dictation::stop,
        onToggleMute = dictation::toggleMute,
    )
}

/** The composer's dictation parts for [state], seen from the composer of [draftKey]. */
fun composerDictationOf(
    state: DictationState,
    draftKey: String,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onToggleMute: () -> Unit,
): ComposerDictation {
    val mine = state.isTaking(draftKey)
    return ComposerDictation(
        ownsDraft = mine,
        status = { if (mine) DictationStatus(state) },
        microphone = { DictationMicButton(state, draftKey, onStart, onStop) },
        replacesSend =
            if (mine && state.phase != DictationPhase.Finishing) {
                { DictationMuteButton(state.muted, onToggleMute) }
            } else {
                null
            },
    )
}

/** The microphone: starts a take, and while this composer's take runs, stops it (or, finishing, stops waiting). */
@Composable
fun DictationMicButton(
    state: DictationState,
    draftKey: String,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val mine = state.isTaking(draftKey)
    val roles = PaiColors.roles
    val (icon, tint, label) =
        when {
            !mine -> Triple(DictationIcons.Mic, null, R.string.sessiontools_dictation_start)
            state.phase == DictationPhase.Recording ->
                Triple(DictationIcons.Stop, MaterialTheme.colorScheme.error, R.string.sessiontools_dictation_stop)
            state.phase == DictationPhase.Finishing ->
                Triple(DictationIcons.Hourglass, roles.warn, R.string.sessiontools_dictation_stop_waiting)
            else -> Triple(DictationIcons.Hourglass, roles.warn, R.string.sessiontools_dictation_stop)
        }
    IconButton(
        onClick = if (mine) onStop else onStart,
        enabled = mine || !state.isActive,
        modifier = Modifier.testTag(DictationTags.MIC),
    ) {
        Icon(
            icon,
            contentDescription = stringResource(label),
            tint = tint ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A dot and a word above the field: recording, muted, holding back silence, reconnecting, finishing. */
@Composable
fun DictationStatus(state: DictationState) {
    val roles = PaiColors.roles
    val recording = state.phase == DictationPhase.Recording && !state.muted
    val color = if (recording) MaterialTheme.colorScheme.error else roles.warn
    val text =
        when (state.phase) {
            DictationPhase.Connecting -> R.string.sessiontools_dictation_connecting
            DictationPhase.Reconnecting -> R.string.sessiontools_dictation_reconnecting
            DictationPhase.Finishing -> R.string.sessiontools_dictation_finishing
            else ->
                when {
                    state.muted -> R.string.sessiontools_dictation_muted
                    state.withholding -> R.string.sessiontools_dictation_holding_silence
                    else -> R.string.sessiontools_dictation_recording
                }
        }
    Row(
        Modifier.padding(start = 12.dp, bottom = 4.dp).testTag(DictationTags.STATUS),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(stringResource(text), style = MaterialTheme.typography.labelMedium, color = color)
    }
}

/**
 * Takes Send's place while recording: sending half a sentence would leave the rest arriving into an empty
 * composer.
 */
@Composable
fun DictationMuteButton(
    muted: Boolean,
    onToggle: () -> Unit,
) {
    // A filled disc, so it never reads as a second microphone button beside the one that stops the take.
    FilledIconButton(
        onClick = onToggle,
        modifier = Modifier.testTag(DictationTags.MUTE),
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = if (muted) PaiColors.roles.warn else MaterialTheme.colorScheme.primary,
            ),
    ) {
        Icon(
            if (muted) DictationIcons.MicOff else DictationIcons.Mic,
            contentDescription =
                stringResource(
                    if (muted) R.string.sessiontools_dictation_unmute else R.string.sessiontools_dictation_mute,
                ),
        )
    }
}

/** The glyphs dictation needs that the core icon set lacks, from Material's own 24dp paths. */
internal object DictationIcons {
    private fun glyph(
        name: String,
        path: String,
    ): ImageVector =
        ImageVector
            .Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val Mic =
        glyph(
            "Mic",
            "M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 " +
                "5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z",
        )
    val MicOff =
        glyph(
            "MicOff",
            "M19 11h-1.7c0 .74-.16 1.43-.43 2.05l1.23 1.23c.56-.98.9-2.09.9-3.28z" +
                "m-4.02.17c0-.06.02-.11.02-.17V5c0-1.66-1.34-3-3-3S9 3.34 9 5v.18l5.98 5.99z" +
                "M4.27 3L3 4.27l6.01 6.01V11c0 1.66 1.33 3 2.99 3 .22 0 .44-.03.65-.08l1.66 1.66" +
                "c-.71.33-1.5.52-2.31.52-2.76 0-5.3-2.1-5.3-5.1H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28" +
                "c.91-.13 1.77-.45 2.54-.9L19.73 21 21 19.73 4.27 3z",
        )
    val Stop = glyph("Stop", "M6 6h12v12H6z")
    val Hourglass =
        glyph(
            "Hourglass",
            "M6 2v6h.01L6 8.01 10 12l-4 4 .01.01H6V22h12v-5.99h-.01L18 16l-4-4 4-3.99-.01-.01H18V2H6z" +
                "m10 14.5V20H8v-3.5l4-4 4 4zm-4-5l-4-4V4h8v3.5l-4 4z",
        )
}
