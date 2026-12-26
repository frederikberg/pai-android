package com.frederikberg.pai.dictation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.tellPutIntoNew
import com.frederikberg.pai.kit.dictation.KeptRecording
import com.frederikberg.pai.kit.dictation.TranscribeResult
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.playback.PlaybackModel
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.launch
import java.time.Instant

/** What was dictated on this phone; [sessionId] is the message Insert writes into. */
@Composable
fun PastRecordingsRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    sessionId: String?,
) {
    val dictation = graph.dictation(connection)
    val library = dictation.recordings
    val recordings by library.recordings.collectAsState()
    val transcribing by library.transcribing.collectAsState()
    val context = graph.appContext
    PastRecordingsScreen(
        recordings,
        transcribing,
        onBack = nav::back,
        onInsert = {
            dictation.insert(sessionId ?: NEW_DRAFT_KEY, it.words)
            if (sessionId == null) graph.tellPutIntoNew()
            nav.back()
        },
        onTranscribe = { recording ->
            // The person may leave this page while the server writes it down.
            graph.appScope.launch {
                val sentence =
                    when (val result = library.transcribe(recording.id)) {
                        is TranscribeResult.Words ->
                            R.string.sessiontools_recording_nothing_heard.takeIf { result.text.isEmpty() }
                        TranscribeResult.NoConnection -> R.string.sessiontools_recording_offline_kept
                        TranscribeResult.Failed -> R.string.sessiontools_recording_failed
                    }
                if (sentence != null) graph.notices.show(context.getString(sentence))
            }
        },
        onDelete = { recording ->
            library.delete(recording.id)
            graph.notices.show(
                context.getString(R.string.sessiontools_recording_deleted),
                context.getString(R.string.sessiontools_undo),
            ) { library.undoDelete(recording.id) }
        },
    )
}

@Composable
fun PastRecordingsScreen(
    recordings: List<KeptRecording>,
    transcribing: Set<String>,
    onBack: () -> Unit,
    onInsert: (KeptRecording) -> Unit,
    onTranscribe: (KeptRecording) -> Unit,
    onDelete: (KeptRecording) -> Unit,
) = PaiScaffold(
    topBar = { PushedBar(stringResource(R.string.sessiontools_past_recordings_title), onBack) },
) { padding ->
    if (recordings.isEmpty()) {
        EmptyState(
            PaiIcons.mic,
            stringResource(R.string.sessiontools_recordings_empty_title),
            stringResource(R.string.sessiontools_recordings_empty_text),
            Modifier.padding(padding),
            hue = PaiHue.Rose,
        )
        return@PaiScaffold
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "note") {
            Text(
                stringResource(R.string.sessiontools_recordings_note),
                style = PaiType.body2,
                color = PaiColors.current.on2,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        items(recordings, key = { it.id }) { recording ->
            RecordingCard(recording, recording.id in transcribing, onInsert, onTranscribe, onDelete)
        }
    }
}

@Composable
private fun RecordingCard(
    recording: KeptRecording,
    working: Boolean,
    onInsert: (KeptRecording) -> Unit,
    onTranscribe: (KeptRecording) -> Unit,
    onDelete: (KeptRecording) -> Unit,
) {
    val again =
        stringResource(
            if (recording.words.isEmpty() && !recording.complete) {
                R.string.sessiontools_recording_transcribe
            } else {
                R.string.sessiontools_recording_again
            },
        )
    val delete = stringResource(R.string.sessiontools_recording_delete)
    val facts =
        stringResource(
            R.string.sessiontools_recording_row,
            PaiTime.moment(LocalContext.current, Instant.ofEpochMilli(recording.startedAtMs)),
            PlaybackModel.formatClock(recording.durationMs.toInt()),
        )
    val state =
        when {
            working -> R.string.sessiontools_recording_working
            recording.words.isNotEmpty() && !recording.complete -> R.string.sessiontools_recording_part
            else -> null
        }
    PaiCard(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        PaiRow(
            title =
                recording.words.ifEmpty {
                    stringResource(
                        if (recording.complete) {
                            R.string.sessiontools_recording_nothing_heard
                        } else {
                            R.string.sessiontools_recording_no_words
                        },
                    )
                },
            second = facts + (state?.let { "\n" + stringResource(it) } ?: ""),
            titleStyle =
                if (recording.words.isEmpty()) {
                    PaiType.body.copy(
                        color = PaiColors.current.on2,
                    )
                } else {
                    PaiType.body.written
                },
            titleLines = 3,
            secondLines = 4,
            atFirstLine = true,
            marks = {
                if (recording.words.isNotEmpty()) {
                    PaiChip(
                        stringResource(R.string.sessiontools_recording_insert),
                        icon = PaiIcons.add,
                        onClick = { onInsert(recording) },
                    )
                }
                if (!recording.complete && !working) {
                    PaiChip(again, icon = PaiIcons.refresh, onClick = { onTranscribe(recording) })
                }
            },
            trailing = {
                MoreButton {
                    Item(again, PaiIcons.refresh, enabled = !working) { onTranscribe(recording) }
                    Item(delete, PaiIcons.delete, danger = true) { onDelete(recording) }
                }
            },
        )
    }
}
