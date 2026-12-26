package com.frederikberg.pai.dictation

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.dictation.Dictation
import com.frederikberg.pai.kit.dictation.DictationPhase
import com.frederikberg.pai.kit.dictation.EndedTake
import com.frederikberg.pai.kit.dictation.TakeMode
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.StateDot
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object RecordingTags {
    const val BAR = "recording-bar"
    const val CANCEL = "recording-cancel"
    const val DONE = "recording-done"
    const val WORDS = "recording-words"
}

/**
 * A recording in place of the field it writes into: it starts when it is shown, asks for the microphone when it has
 * to, and shows the time, the level, Cancel and Done.
 *
 * [target] names what the words are for, one per field; there is one microphone, so a second bar ends the first and the
 * first keeps its words. [onWords] gets all words of this take so far each time they change, and an empty text when
 * they are taken back; [DictatedText] puts them into a field at its cursor. [onEnd] is called with whether they are
 * kept: true after Done, false after Cancel or when nothing could be recorded, and the bar goes. Undo after a Cancel
 * hands the words to [onWords] again and ends once more, with true.
 *
 * Whoever shows the bar keeps "it is shown" in a saved state: a rotation then finds the take running. Leaving the
 * screen ends the take. Whatever happens, the recording is among the past ones.
 */
@Composable
fun RecordingBar(
    graph: AppGraph,
    connection: Connection,
    target: String,
    onWords: (String) -> Unit,
    onEnd: (kept: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = TakeBar(graph, connection, target, modifier, onWords = onWords, onEnd = onEnd)

/** [RecordingBar] with what only the message box needs: a take that writes into its draft outlives the screen. */
@Composable
internal fun TakeBar(
    graph: AppGraph,
    connection: Connection,
    target: String,
    modifier: Modifier = Modifier,
    /** The text in front of the words when they go into the draft [target]; null when the caller places them. */
    draftText: (() -> String)? = null,
    mode: TakeMode? = null,
    showWords: Boolean = false,
    onWords: (String) -> Unit = {},
    onEnd: (kept: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val dictation = graph.dictation(connection)
    val state by dictation.state.collectAsState()
    val ended by dictation.ended.collectAsState()
    val levels by dictation.levels.collectAsState()
    var takeId by rememberSaveable(target) { mutableStateOf<String?>(null) }
    var asked by rememberSaveable(target) { mutableStateOf(false) }
    var refused by rememberSaveable(target) { mutableStateOf(false) }
    var askable by rememberSaveable(target) { mutableStateOf(false) }
    val hand by rememberUpdatedState(onWords)
    val end by rememberUpdatedState(onEnd)

    fun begin() {
        refused = false
        takeId =
            dictation.start(
                target,
                draftText?.invoke().orEmpty(),
                mode ?: graph.takeMode(connection),
                draftText != null,
            )
    }

    fun conclude(over: EndedTake) {
        dictation.acknowledge(over.id)
        hand(if (over.kept) over.words else "")
        end(over.kept)
        if (!over.kept) {
            offerUndo(graph, dictation, over) {
                hand(it)
                end(true)
            }
        }
    }

    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Asked after every answer: a second no is the one Android takes for good.
            askable =
                !granted &&
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO) == true
            if (granted) begin() else refused = true
        }
    LaunchedEffect(target) {
        val known = takeId
        val running = dictation.state.value
        val over = dictation.ended.value
        when {
            known != null -> {
                val gone = running.takeId != known && over?.id != known
                // The process this take ran in died: what was heard until then is with its recording.
                if (gone) {
                    dictation.recordings.recordings.value
                        .firstOrNull { it.id == known }
                        ?.let { hand(it.words) }
                    end(true)
                }
            }
            running.isTaking(target) -> takeId = running.takeId
            over?.target == target && over.problem != null -> takeId = over.id
            asked -> Unit
            MicrophoneCapture(context).hasPermission -> begin()
            else -> {
                asked = true
                permission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
    // Allowed in the phone's settings meanwhile: the recording that was asked for begins.
    LifecycleResumeEffect(target) {
        if (refused && MicrophoneCapture(context).hasPermission) begin()
        onPauseOrDispose { }
    }
    val mine = takeId != null && state.takeId == takeId
    LaunchedEffect(mine, state.words) { if (mine && state.words.isNotEmpty()) hand(state.words) }
    val over = ended?.takeIf { it.id == takeId }
    LaunchedEffect(over) { if (over != null && over.problem == null) conclude(over) }
    DisposableEffect(target) {
        dictation.watching = target
        onDispose {
            if (dictation.watching == target) dictation.watching = null
            val leaving = activity?.isChangingConfigurations != true
            if (draftText == null && leaving && dictation.state.value.isTaking(target)) dictation.stop()
        }
    }
    val seconds by produceState(0L, mine, state.startedAtMs) {
        while (mine) {
            val elapsed = SystemClock.elapsedRealtime() - state.startedAtMs
            value = elapsed / 1000
            delay(1000 - elapsed % 1000)
        }
    }

    val problem = over?.problem
    RecordingBarContent(
        view =
            when {
                refused -> RecordingView.NotAllowed(askable)
                problem != null -> RecordingView.Ended(textOf(context, problem))
                state.phase == DictationPhase.Finishing && mine -> RecordingView.Finishing
                else ->
                    RecordingView.Recording(
                        seconds,
                        levels,
                        offline = mine && state.phase == DictationPhase.Reconnecting,
                        later = mine && state.mode == TakeMode.Batch,
                    )
            },
        words = if (showWords && mine) state.words else "",
        onCancel = { if (mine) dictation.cancel() else end(false) },
        onDone = {
            when {
                refused && askable -> permission.launch(Manifest.permission.RECORD_AUDIO)
                refused -> context.startActivity(appSettings(context.packageName))
                over != null -> conclude(over)
                else -> dictation.stop()
            }
        },
        modifier = modifier,
    )
}

private fun appSettings(packageName: String) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun offerUndo(
    graph: AppGraph,
    dictation: Dictation,
    over: EndedTake,
    hand: (String) -> Unit,
) {
    // A slip of the finger left nothing to bring back.
    if (dictation.recordings.recordings.value
            .none { it.id == over.id }
    ) {
        return
    }
    val context = graph.appContext
    graph.notices.show(
        context.getString(R.string.sessiontools_recording_discarded),
        context.getString(R.string.sessiontools_undo),
    ) {
        graph.appScope.launch {
            val words = dictation.restore(over)
            if (words.isEmpty()) graph.notices.show(context.getString(R.string.sessiontools_recording_offline_kept))
            withContext(Dispatchers.Main) {
                if (words.isNotEmpty()) hand(words)
            }
        }
    }
}

/** What the recording bar says. */
sealed interface RecordingView {
    data class Recording(
        val seconds: Long,
        val levels: List<Float>,
        /** The connection is down; what is said meanwhile is recorded and made out later. */
        val offline: Boolean = false,
        /** The words come after Done. */
        val later: Boolean = false,
    ) : RecordingView

    data object Finishing : RecordingView

    /** The microphone was refused; [askable] while Android would still ask the person again. */
    data class NotAllowed(
        val askable: Boolean = false,
    ) : RecordingView

    /** The take is over and [sentence] says why, or what is missing. */
    data class Ended(
        val sentence: String,
    ) : RecordingView
}

@Composable
fun RecordingBarContent(
    view: RecordingView,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    words: String = "",
) {
    val colors = PaiColors.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (words.isNotEmpty()) {
            val scroll = rememberScrollState()
            LaunchedEffect(words, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
            Text(
                words,
                style = PaiType.body.written,
                color = colors.on2,
                modifier =
                    Modifier
                        .heightIn(max = 168.dp)
                        .verticalScroll(scroll)
                        .padding(horizontal = 12.dp)
                        .testTag(RecordingTags.WORDS),
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(colors.field)
                .heightIn(min = 52.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag(RecordingTags.BAR),
            verticalArrangement = Arrangement.Center,
        ) {
            val sentence =
                when (view) {
                    is RecordingView.Recording ->
                        when {
                            view.offline -> stringResource(R.string.sessiontools_recording_offline)
                            view.later -> stringResource(R.string.sessiontools_recording_later)
                            else -> null
                        }
                    RecordingView.Finishing -> stringResource(R.string.sessiontools_dictation_finishing)
                    is RecordingView.NotAllowed ->
                        stringResource(
                            if (view.askable) {
                                R.string.sessiontools_recording_ask_again
                            } else {
                                R.string.sessiontools_recording_not_allowed
                            },
                        )
                    is RecordingView.Ended -> view.sentence
                }
            val recording = view as? RecordingView.Recording
            val stacked = isLargeText()
            if (recording != null && stacked) Meter(recording, Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            if (sentence != null && (stacked || view !is RecordingView.Finishing)) Sentence(sentence)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (view !is RecordingView.Ended) {
                    PaiButton(
                        stringResource(R.string.sessiontools_recording_cancel),
                        onCancel,
                        Modifier.testTag(RecordingTags.CANCEL),
                        style = PaiButtonStyle.Text,
                    )
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (recording != null && !stacked) Meter(recording)
                    if (view is RecordingView.Finishing && !stacked) Sentence(sentence.orEmpty())
                }
                PaiButton(
                    stringResource(
                        when (view) {
                            is RecordingView.Recording -> R.string.sessiontools_recording_done
                            RecordingView.Finishing -> R.string.sessiontools_recording_do_not_wait
                            is RecordingView.NotAllowed ->
                                if (view.askable) {
                                    R.string.sessiontools_recording_allow
                                } else {
                                    R.string.sessiontools_recording_settings
                                }
                            is RecordingView.Ended -> R.string.sessiontools_recording_ok
                        },
                    ),
                    onDone,
                    Modifier.testTag(RecordingTags.DONE),
                    style = if (view is RecordingView.Finishing) PaiButtonStyle.Text else PaiButtonStyle.Filled,
                )
            }
        }
    }
}

@Composable
private fun Sentence(text: String) =
    Text(
        text,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier =
            Modifier
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
    )

/** The red dot, the time and the twelve bars that move with the voice and stand still in silence. */
@Composable
private fun Meter(
    view: RecordingView.Recording,
    modifier: Modifier = Modifier,
) {
    val colors = PaiColors.current
    val time = PlaybackModel.formatClock((view.seconds * 1000).toInt())
    val spoken = stringResource(R.string.sessiontools_recording_time_cd, time)
    Row(
        modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StateDot(colors.red.solid)
        Text(time, style = PaiType.label, color = colors.on, maxLines = 1)
        Row(
            Modifier.height(24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            view.levels.forEach { level ->
                Box(Modifier.size(3.dp, (4 + 20 * level).dp).background(colors.accentText, CircleShape))
            }
        }
    }
}
