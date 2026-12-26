package com.frederikberg.pai.feedback

import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.PickedFiles
import com.frederikberg.pai.dictation.RecordingBar
import com.frederikberg.pai.kit.feedback.Report
import com.frederikberg.pai.kit.feedback.SendOutcome
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.sessions.sessionDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val THUMBNAIL_EDGE = 320

/** "Report a problem", about the session [sessionId] when it was opened from one. */
@Composable
fun ReportProblemRoute(
    graph: AppGraph,
    connection: Connection,
    sessionId: String?,
    nav: AppNavigator,
) {
    val context = LocalContext.current
    val store = remember(graph, connection) { graph.reportStore(connection) }
    val state by store.state.collectAsState()
    var prepared by rememberSaveable { mutableStateOf(false) }
    val window = LocalActivity.current?.window
    // Asked for while this page is composed, when the screen it was opened from is still the one drawn.
    val before = remember { window?.takeIf { !prepared }?.let(ScreenCapture::of) }
    LaunchedEffect(state.restored) {
        if (!state.restored || prepared) return@LaunchedEffect
        prepared = true
        val waited = store.state.value.draft.id
        store.reopen()
        // A report that came back keeps the session it was about.
        if (store.state.value.draft.id == waited) store.setSession(sessionId)
        before?.await()?.let { store.addFile("screen.jpg", "image/jpeg", it, isScreen = true) }
    }
    DisposableEffect(store) {
        onDispose { if (window != null) graph.appScope.launch { store.dropIfOnlyScreen() } }
    }

    // While a report is on its way it stays on the page, though the store has already queued it.
    var sending by remember { mutableStateOf<Report?>(null) }
    var outcome by remember { mutableStateOf<SendOutcome?>(null) }
    val draft = sending ?: state.draft
    val send = {
        sending = state.draft
        outcome = null
        graph.appScope.launch {
            val result = store.send(sentAlong())
            withContext(Dispatchers.Main) {
                graph.announce(context, result)
                outcome = result
                sending = null
            }
        }
        Unit
    }
    LaunchedEffect(outcome) {
        if (outcome == SendOutcome.Sent || outcome == SendOutcome.Kept) nav.back()
    }

    val named = draft.sessionId
    val session by
        remember(connection, named) {
            named?.let { graph.sessionDirectory(connection).session(it) } ?: MutableStateFlow(null)
        }.collectAsState()
    LaunchedEffect(named) { named?.let { graph.sessionDirectory(connection).refresh(it) } }

    val pictures = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(draft.files) {
        draft.files.filter { it.id !in pictures && it.type.startsWith("image/") }.forEach { file ->
            val bytes = store.bytes(file.id) ?: return@forEach
            withContext(Dispatchers.Default) { thumbnail(bytes) }?.let { pictures[file.id] = it.asImageBitmap() }
        }
    }

    val add = { uris: List<Uri> ->
        graph.appScope.launch {
            PickedFiles.read(context, uris).forEach { store.addFile(it.filename, it.contentType, it.bytes) }
        }
        Unit
    }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Report.MOST_FILES)) {
            add(it)
        }
    val noCamera = stringResource(R.string.feedback_no_camera)
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            if (taken) target?.let { add(listOf(Uri.parse(it))) }
        }

    key(draft.id, state.restored) {
        val field = rememberTextFieldState(draft.text)
        LaunchedEffect(field) {
            snapshotFlow { field.text.toString() }.collect { if (sending == null) store.setText(it) }
        }
        var dictating by rememberSaveable { mutableStateOf(false) }
        val words = remember { Dictated(field) }
        ReportScreen(
            state =
                ReportView(
                    draft = draft,
                    sessionName = session?.let(SessionRows::title),
                    sentAlong = sentAlong(),
                    pictures = pictures,
                    sending = sending != null,
                    restored = state.restored,
                ),
            field = field,
            dictation =
                if (!dictating) {
                    null
                } else {
                    { modifier ->
                        RecordingBar(
                            graph,
                            connection,
                            target = "feedback",
                            onWords = words::show,
                            onEnd = { kept ->
                                if (!kept) words.takeBack()
                                dictating = false
                            },
                            modifier = modifier,
                        )
                    }
                },
            onDictate = {
                words.begin()
                dictating = true
            },
            onClose = nav::back,
            onSend = send,
            onDiscard = {
                graph.appScope.launch { store.discard() }
                nav.back()
            },
            onAddPicture = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onTakePhoto = {
                val uri = PickedFiles.cameraTarget(context)
                target = uri.toString()
                runCatching { camera.launch(uri) }
                    .onFailure { graph.notices.show(noCamera) }
            },
            onRemove = { graph.appScope.launch { store.removeFile(it) } },
            onInclude = store::setIncludeSession,
            onSpace = {
                store.chooseSpace(it)
                send()
            },
        )
    }
}

/** Puts the words of a take where the cursor stood when it began. */
private class Dictated(
    private val field: TextFieldState,
) {
    private var head = ""
    private var tail = ""

    fun begin() {
        val text = field.text.toString()
        head = text.substring(0, field.selection.min)
        tail = text.substring(field.selection.max)
    }

    fun show(words: String) {
        val space = if (head.isEmpty() || head.last().isWhitespace() || words.isEmpty()) "" else " "
        val start = head + space + words
        field.edit {
            replace(0, length, start + tail)
            selection = TextRange(start.length)
        }
    }

    fun takeBack() {
        field.edit {
            replace(0, length, head + tail)
            selection = TextRange(head.length)
        }
    }
}

private fun thumbnail(bytes: ByteArray): android.graphics.Bitmap? {
    val bounds =
        android.graphics.BitmapFactory
            .Options()
            .apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= THUMBNAIL_EDGE) sample *= 2
    val options =
        android.graphics.BitmapFactory
            .Options()
            .apply { inSampleSize = sample }
    return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}
