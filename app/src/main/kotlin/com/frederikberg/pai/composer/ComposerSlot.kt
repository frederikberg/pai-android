package com.frederikberg.pai.composer

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.ReadAs
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.dictation.composerDictation
import com.frederikberg.pai.dictation.dictation
import com.frederikberg.pai.kit.api.getSkillsForNewSession
import com.frederikberg.pai.kit.api.getSkillsOfSession
import com.frederikberg.pai.kit.composer.BuiltinCommands
import com.frederikberg.pai.kit.composer.ComposerHub
import com.frederikberg.pai.kit.composer.OutboxEntry
import com.frederikberg.pai.kit.composer.OutboxTarget
import com.frederikberg.pai.kit.composer.PasteMarkers
import com.frederikberg.pai.kit.composer.PromptKeywords
import com.frederikberg.pai.kit.composer.SessionActionResult
import com.frederikberg.pai.kit.composer.SkillMentions
import com.frederikberg.pai.kit.drafts.ComposerAttachment
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.drafts.PickedFile
import com.frederikberg.pai.kit.drafts.PictureReading
import com.frederikberg.pai.kit.drafts.StagedState
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.playback.playback
import com.frederikberg.pai.sessions.sessionDirectory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What a composer writes into. */
sealed interface ComposerTarget {
    data class Session(
        val id: String,
    ) : ComposerTarget

    data object NewSession : ComposerTarget
}

/**
 * The composer, as the session screen and a report's owner bar host it: text kept as a server draft,
 * files, the session actions, and the resume bar in its place when the session is not running here.
 */
@Composable
fun ComposerSlot(
    graph: AppGraph,
    connection: Connection,
    target: ComposerTarget,
    modifier: Modifier = Modifier,
) {
    val directory = graph.sessionDirectory(connection)
    val session = (target as? ComposerTarget.Session)?.let { directory.session(it.id).collectAsState().value }
    val hub = graph.composerHub(connection)
    val taking by graph.dictation(connection).state.collectAsState()
    if (session != null) {
        val stop = NotDrivable.of(session)
        // A take keeps its composer, whatever happens to the session meanwhile: the microphone outlives that state.
        if (stop != null && !taking.isTaking(session.id)) {
            val scope = rememberCoroutineScope()
            ResumeBar(
                reason = stop,
                closeNote = closeNoteText(session),
                onResume = { scope.launch { tellResult(graph, hub.resume(session.id), R.string.compose_resumed) } },
                modifier = modifier,
            )
            return
        }
    }
    ComposerPanel(graph, connection, target, session, modifier)
}

/**
 * The composer itself. [newSessionTarget] turns the draft into a new session's first message; it is
 * asked for only when [target] is [ComposerTarget.NewSession]. [onQueued] hears of each message sent.
 */
@Composable
internal fun ComposerPanel(
    graph: AppGraph,
    connection: Connection,
    target: ComposerTarget,
    session: Session?,
    modifier: Modifier = Modifier,
    sessionType: String? = null,
    newSessionTarget: (ComposerHub) -> OutboxTarget = { it.newSessionTarget(noMemory = false) },
    onQueued: (OutboxEntry) -> Unit = {},
) {
    val hub = graph.composerHub(connection)
    val key = (target as? ComposerTarget.Session)?.id ?: NEW_DRAFT_KEY
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val field = remember(key) { TextFieldState(hub.drafts.get(key).text) }
    val revision by hub.drafts.revision.collectAsState()
    // The field owns its text while typing; the draft is read back only when it changed from outside.
    LaunchedEffect(key, revision) {
        val stored = hub.drafts.get(key).text
        if (field.text.toString() != stored) field.setTextAndPlaceCursorAtEnd(stored)
    }
    // The first value is the draft the field was created from: writing it back could blank a draft restored meanwhile.
    LaunchedEffect(key) { snapshotFlow { field.text.toString() }.drop(1).collect { hub.drafts.setText(key, it) } }
    LaunchedEffect(key) { hub.pollWhileShown() }
    DisposableEffect(key) { onDispose { hub.drafts.flush(key) } }

    val skillNames by produceState(emptyList<String>(), key, sessionType) {
        value =
            runCatching {
                if (target is ComposerTarget.Session) {
                    connection.api.getSkillsOfSession(target.id)
                } else {
                    connection.api.getSkillsForNewSession(sessionType ?: "home")
                }
            }.getOrNull()?.skills?.map { it.name }.orEmpty()
    }

    val chips by remember(key) { hub.attachments.state.map { it.chips(key).map(::chipOf) } }.collectAsState(emptyList())
    // The picture whose switch is open, by chip id; its row is read from the store so the sheet follows the reading.
    var switching by rememberSaveable(key) { mutableStateOf<String?>(null) }
    val attachmentState by hub.attachments.state.collectAsState()
    val switchingRow = switching?.let { id -> attachmentState.chips(key).firstOrNull { it.id == id }?.serverRow }
    val text = field.text.toString()
    val caret = field.selection.end
    // The token the caret is completing is offered as completions only, never also as a mention or typo.
    val completing = if (field.selection.collapsed) skillCompletion(text, caret, skillNames) else null
    val marks =
        PromptMarksView(
            builtinCommand = BuiltinCommands.find(text),
            mentions = SkillMentions.find(text, skillNames).filter { it.start != completing?.start },
            keywords = PromptKeywords.words(text),
            completions = completing?.candidates.orEmpty(),
        )

    fun stage(uris: List<Uri>) {
        scope.launch { hub.attachments.addFiles(key, PickedFiles.read(context, uris)) }
    }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { stage(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { stage(it) }
    // Kept across the activity being recreated while the camera app is in front.
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            cameraUri?.takeIf { taken }?.let { stage(listOf(it)) }
        }

    val dictation = composerDictation(graph, connection, key) { field.text.toString() }
    val sessionId = (target as? ComposerTarget.Session)?.id
    val playback = sessionId?.let { graph.playback(connection) }
    val playbackState = playback?.state?.collectAsState()
    val processActions = session?.kind != SessionKind.Ultrafast
    ComposerBar(
        field = field,
        chips = chips,
        marks = marks,
        actions =
            listOf(ComposerAction.Photo, ComposerAction.File, ComposerAction.Camera) +
                when {
                    sessionId == null -> emptyList()
                    processActions ->
                        listOf(
                            ComposerAction.Stop,
                            ComposerAction.UndoSend,
                            ComposerAction.SendNow,
                            ComposerAction.MoveToBackground,
                        )
                    else -> listOf(ComposerAction.Stop, ComposerAction.UndoSend)
                },
        canSend = (text.isNotBlank() || chips.isNotEmpty()) && !dictation.ownsDraft,
        onSend = {
            val outbox =
                if (target is ComposerTarget.Session) OutboxTarget.Session(target.id) else newSessionTarget(hub)
            hub.send(outbox)?.let(onQueued)
        },
        onAction = { action ->
            when (action) {
                ComposerAction.Photo ->
                    photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                ComposerAction.File -> files.launch(arrayOf("*/*"))
                ComposerAction.Camera ->
                    PickedFiles.cameraTarget(context).also {
                        cameraUri = it
                        camera.launch(it)
                    }
                ComposerAction.Stop ->
                    sessionId?.let { act(graph, scope, R.string.compose_stopped) { hub.interrupt(it) } }
                ComposerAction.UndoSend -> sessionId?.let(hub::undoSend)
                ComposerAction.SendNow ->
                    sessionId?.let { act(graph, scope, R.string.compose_sent_now) { hub.sendQueuedNow(it) } }
                ComposerAction.MoveToBackground ->
                    sessionId?.let { id ->
                        act(graph, scope, R.string.compose_moved_to_background) { hub.moveToBackground(id) }
                    }
            }
        },
        onRemoveChip = { hub.attachments.remove(key, it) },
        onRetryChip = { hub.attachments.retryUpload(key, it) },
        onOpenChip = { switching = it },
        onFixMention = { mention ->
            val (fixed, at) = SkillMentions.replace(text, mention.start, mention.end, mention.name)
            field.edit {
                replace(0, length, fixed)
                selection = TextRange(at)
            }
        },
        onComplete = { name ->
            completing?.let { completion ->
                val (completed, at) = SkillMentions.replace(text, completion.start, completion.end, name)
                field.edit {
                    replace(0, length, completed)
                    selection = TextRange(at)
                }
            }
        },
        onPasteImages = { uris ->
            scope.launch {
                val picked = PickedFiles.read(context, uris)
                if (picked.isEmpty()) return@launch
                val current = field.text.toString()
                val attached =
                    hub.attachments.state.value
                        .chips(key)
                        .map(::nameOf)
                val (names, markers) = PasteMarkers.name(picked.map { it.filename }, current, attached)
                val caretRange = field.selection
                val (withMarkers, at) = PasteMarkers.insert(markers, current, caretRange.start, caretRange.end)
                field.edit {
                    replace(0, length, withMarkers)
                    selection = TextRange(at)
                }
                hub.attachments.addFiles(
                    key,
                    picked.zip(names).map { (file, name) -> PickedFile(name, file.contentType, file.bytes) },
                )
            }
        },
        modifier = modifier,
        dictation = dictation,
        playbackOn = sessionId?.let { playbackState?.value?.isOn(it) },
        onTogglePlayback = {
            if (sessionId != null && playback != null) {
                playback.setSessionPlayback(sessionId, !playback.state.value.isOn(sessionId))
            }
        },
    )
    val chipId = switching
    if (chipId != null && switchingRow != null) {
        PictureTextSheet(
            name = switchingRow.filename,
            row = switchingRow,
            textOf = { hub.attachments.textOf(key, chipId) },
            onSwitch = { on ->
                scope.launch {
                    hub.attachments
                        .setReadAs(
                            key,
                            chipId,
                            if (on) ReadAs.Text else ReadAs.Image,
                        )?.let { graph.notices.show(it) }
                }
            },
            onDismiss = { switching = null },
        )
    }
}

private fun skillCompletion(
    text: String,
    caret: Int,
    names: List<String>,
) = if (names.isEmpty()) null else SkillMentions.completion(text, caret, names)

private fun chipOf(attachment: ComposerAttachment): AttachmentChip =
    when (attachment) {
        is ComposerAttachment.Staged ->
            AttachmentChip(
                attachment.id,
                attachment.staged.file.filename,
                when (attachment.staged.state) {
                    StagedState.Uploading -> ChipState.Uploading
                    StagedState.Uploaded -> ChipState.Ready
                    StagedState.Failed -> ChipState.Failed
                },
                PictureReading.markOf(attachment.serverRow),
                PictureReading.canSwitch(attachment.serverRow),
            )
        is ComposerAttachment.Remote ->
            AttachmentChip(
                attachment.id,
                attachment.row.filename,
                ChipState.Ready,
                PictureReading.markOf(attachment.row),
                PictureReading.canSwitch(attachment.row),
            )
    }

private fun nameOf(attachment: ComposerAttachment): String =
    when (attachment) {
        is ComposerAttachment.Staged -> attachment.staged.file.filename
        is ComposerAttachment.Remote -> attachment.row.filename
    }

private fun act(
    graph: AppGraph,
    scope: CoroutineScope,
    done: Int,
    block: suspend () -> SessionActionResult,
) {
    scope.launch { tellResult(graph, block(), done) }
}

private fun tellResult(
    graph: AppGraph,
    result: SessionActionResult,
    done: Int,
) {
    val context = graph.appContext
    val text =
        when (result) {
            SessionActionResult.Done -> context.getString(done)
            SessionActionResult.NothingToDo -> context.getString(R.string.compose_action_nothing)
            is SessionActionResult.Refused ->
                REFUSALS[result.reason]?.let(context::getString)
                    ?: result.reason
                    ?: context.getString(R.string.compose_action_refused)
            SessionActionResult.Unavailable -> context.getString(R.string.compose_action_unavailable)
            is SessionActionResult.Failed -> result.message
        }
    graph.notices.show(text)
}

/** The reasons the server gives for refusing "send now", in words. */
private val REFUSALS =
    mapOf(
        "blocked" to R.string.compose_refused_blocked,
        "prompt_has_draft" to R.string.compose_refused_prompt_has_draft,
        "not_running" to R.string.compose_refused_not_running,
        "pane_unreadable" to R.string.compose_refused_pane_unreadable,
    )
