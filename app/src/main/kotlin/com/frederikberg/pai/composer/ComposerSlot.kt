package com.frederikberg.pai.composer

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.ReadAs
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.dictation.TakeBar
import com.frederikberg.pai.dictation.dictation
import com.frederikberg.pai.dictation.takeMode
import com.frederikberg.pai.kit.api.getSkillsForNewSession
import com.frederikberg.pai.kit.api.getSkillsOfSession
import com.frederikberg.pai.kit.composer.BuiltinCommands
import com.frederikberg.pai.kit.composer.ComposerHub
import com.frederikberg.pai.kit.composer.Outbox
import com.frederikberg.pai.kit.composer.OutboxEntry
import com.frederikberg.pai.kit.composer.OutboxTarget
import com.frederikberg.pai.kit.composer.PasteMarkers
import com.frederikberg.pai.kit.composer.PromptKeywords
import com.frederikberg.pai.kit.composer.SessionActionResult
import com.frederikberg.pai.kit.composer.SkillMentions
import com.frederikberg.pai.kit.dictation.TakeMode
import com.frederikberg.pai.kit.drafts.ComposerAttachment
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.drafts.PickedFile
import com.frederikberg.pai.kit.drafts.PictureReading
import com.frederikberg.pai.kit.drafts.StagedState
import com.frederikberg.pai.kit.live.Reachability
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.LocalAppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.playback.playback
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.transcript.PendingMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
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
    /** The box opens with the microphone on, once. */
    dictate: Boolean = false,
    /** Files the box opens with, added to its message once. */
    attachUris: List<Uri> = emptyList(),
    newSessionTarget: (ComposerHub) -> OutboxTarget = { it.newSessionTarget(noMemory = false) },
    onQueued: (OutboxEntry) -> Unit = {},
    placeholder: String? = null,
    /** The box is what its screen is for: it opens with the cursor in it and the keyboard up. */
    focused: Boolean = target is ComposerTarget.NewSession,
    /** The person wrote, spoke or added something of their own to this draft. */
    onUse: () -> Unit = {},
    /**
     * What Send waits for before the message leaves; it answers why the message must not. A new session's
     * waits for every change of what goes along with it, unless a host asks for more.
     */
    beforeSend: (suspend () -> String?)? = null,
) {
    val hub = graph.composerHub(connection)
    val key = (target as? ComposerTarget.Session)?.id ?: NEW_DRAFT_KEY
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    val field = remember(key) { TextFieldState(hub.drafts.get(key).text) }
    val revision by hub.drafts.revision.collectAsState()
    // The field owns its text while typing; the draft is read back only when it changed from outside.
    LaunchedEffect(key, revision) {
        val stored = hub.drafts.get(key).text
        if (field.text.toString() != stored) field.setTextAndPlaceCursorAtEnd(stored)
    }
    // The first value is the draft the field was created from: writing it back could blank a draft restored meanwhile.
    val used by rememberUpdatedState(onUse)
    LaunchedEffect(key) {
        snapshotFlow { field.text.toString() }.drop(1).collect {
            // A text that came from outside is in the draft already: only what was typed counts as use.
            if (hub.drafts.get(key).text != it) used()
            hub.drafts.setText(key, it)
        }
    }
    LaunchedEffect(key) { hub.pollWhileShown() }
    DisposableEffect(key) {
        hub.shown = key
        onDispose {
            if (hub.shown == key) hub.shown = null
            hub.drafts.flush(key)
        }
    }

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
        used()
        scope.launch { hub.attachments.addFiles(key, PickedFiles.read(context, uris)) }
    }

    var attachedAsked by rememberSaveable(key) { mutableStateOf(false) }
    LaunchedEffect(attachUris) {
        if (attachUris.isEmpty() || attachedAsked) return@LaunchedEffect
        attachedAsked = true
        val picked = PickedFiles.read(context, attachUris)
        hub.attachments.addFiles(key, picked)
        if (picked.size < attachUris.size) graph.notices.show(resources.getString(R.string.compose_share_unreadable))
    }

    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { stage(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { stage(it) }
    // Kept across the activity being recreated while the camera app is in front.
    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
            cameraUri?.takeIf { taken }?.let { stage(listOf(it)) }
        }

    val taker = graph.dictation(connection)
    val taking by taker.state.collectAsState()
    val ended by taker.ended.collectAsState()
    var recording by rememberSaveable(key) { mutableStateOf(false) }
    var otherWay by rememberSaveable(key) { mutableStateOf(false) }
    // A take that outlived this screen, or one that has something to say about its end, is shown again.
    val takes = recording || taking.isTaking(key) || ended?.let { it.target == key && it.problem != null } == true
    var dictated by rememberSaveable(key) { mutableStateOf(false) }
    LaunchedEffect(dictate) {
        if (dictate && !dictated) {
            dictated = true
            recording = true
        }
    }

    val sessionId = (target as? ComposerTarget.Session)?.id
    val playback = sessionId?.let { graph.playback(connection) }
    val playbackState = playback?.state?.collectAsState()
    val nav = LocalAppNavigator.current
    val refusals by hub.refusals.collectAsState()
    val draft =
        hub.drafts.drafts
            .collectAsState()
            .value[key]
    val outboxEntries by hub.outbox.entries.collectAsState()
    val deliveries by hub.deliveries.collectAsState()
    val waiting =
        sessionId != null &&
            (Outbox.entriesFor(outboxEntries, sessionId).isNotEmpty() || deliveries[sessionId]?.hasQueued == true)
    val runs = session?.displayState == DisplayState.Working
    val usualMode = graph.takeMode(connection)
    // The first message of a new session stands here in the person's sight until its session opens.
    var sentHere by rememberSaveable(key) { mutableStateOf<String?>(null) }
    val first = if (sessionId == null) Outbox.firstMessageWaiting(outboxEntries, sentHere) else null
    val reachability by connection.reachability.collectAsState()

    var sending by remember(key) { mutableStateOf(false) }
    val goesAlong = if (target is ComposerTarget.NewSession) graph.goesAlong(connection) else null

    fun queue() {
        val outbox = if (target is ComposerTarget.Session) OutboxTarget.Session(target.id) else newSessionTarget(hub)
        hub.send(outbox)?.let {
            sentHere = it.id
            onQueued(it)
        }
    }

    fun send() {
        val wait = beforeSend ?: goesAlong?.let { { it.settled() } }
        if (wait == null) {
            queue()
        } else if (!sending) {
            sending = true
            // Runs at once where nothing is on its way, so a send that waits for nothing leaves with the tap.
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val refusal = wait()
                    if (refusal != null) graph.notices.show(refusal) else queue()
                } finally {
                    sending = false
                }
            }
        }
    }

    // One that was waiting when the person came here is theirs to follow too.
    LaunchedEffect(first?.id) { first?.takeIf { it.id != sentHere }?.let(onQueued) }

    fun attachPasted(uris: List<Uri>) {
        used()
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
    }
    var plusOpen by rememberSaveable(key) { mutableStateOf(false) }
    // A past text is put into the draft from another screen, so it is noticed on coming back.
    var beforePast by rememberSaveable(key) { mutableStateOf<String?>(null) }
    LaunchedEffect(revision) {
        beforePast?.takeIf { hub.drafts.get(key).text != it }?.let {
            beforePast = null
            used()
        }
    }
    if (first != null) {
        FirstMessage(
            first,
            online = reachability == Reachability.Online,
            onRetry = { hub.retry(first.id) },
            onTakeBack = { hub.takeFirstMessageBack(first.id) },
            modifier = modifier,
        )
    }
    ComposerBar(
        field = field,
        view =
            ComposerView(
                chips = chips,
                marks = marks,
                canSend = first == null && !sending && (text.isNotBlank() || chips.isNotEmpty()),
                turnRuns = runs,
                refusal = refusals[key],
                earlierDraft = draft?.overtaken != null,
                transcribesLater = usualMode == TakeMode.Batch,
                canDictate = !taking.isActive,
            ),
        actions =
            ComposerActions(
                onSend = ::send,
                onSendNow = {
                    if (sessionId != null) {
                        act(graph, graph.appScope, R.string.compose_sent_now) {
                            hub.sendNow(OutboxTarget.Session(sessionId))
                        }
                    }
                },
                onStop = { sessionId?.let { act(graph, scope, R.string.compose_stopped) { hub.interrupt(it) } } },
                onPlus = { plusOpen = true },
                onDictate = {
                    used()
                    otherWay = it
                    recording = true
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
                onPasteImages = ::attachPasted,
                onRestoreDraft = { hub.drafts.restoreOvertaken(key) },
                onDismissRefusal = { hub.dismissRefusal(key) },
            ),
        modifier = modifier,
        placeholder = placeholder ?: stringResource(R.string.compose_placeholder),
        focused = focused,
        recording =
            if (takes) {
                {
                    TakeBar(
                        graph,
                        connection,
                        key,
                        draftText = { field.text.toString() },
                        mode = if (otherWay) other(usualMode) else usualMode,
                        showWords = true,
                        onEnd = { recording = false },
                    )
                }
            } else {
                null
            },
    )
    if (plusOpen) {
        val processActions = sessionId != null && session?.kind != SessionKind.Ultrafast
        val recordings by taker.recordings.recordings.collectAsState()
        PlusSheet(
            view =
                PlusView(
                    clipboardHasPicture = remember { clipboardPictures(context).isNotEmpty() },
                    recordings = recordings.size,
                    readAloud = sessionId?.let { playbackState?.value?.isOn(it) },
                    canSendNow = processActions && waiting && runs,
                    canUndoSend = waiting,
                    canMoveToBackground = processActions && runs,
                ),
            onAction = { action ->
                when (action) {
                    PlusAction.Photo ->
                        photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                    PlusAction.File -> files.launch(arrayOf("*/*"))
                    PlusAction.Camera ->
                        PickedFiles.cameraTarget(context).also {
                            cameraUri = it
                            camera.launch(it)
                        }
                    PlusAction.PastePicture -> attachPasted(clipboardPictures(context))
                    PlusAction.PastMessages -> {
                        beforePast = hub.drafts.get(key).text
                        nav?.open(Route.PastMessages(sessionId))
                    }
                    PlusAction.PastRecordings -> nav?.open(Route.PastRecordings(sessionId))
                    PlusAction.Note -> nav?.open(Route.TemporaryNote(sessionId))
                    PlusAction.UndoSend -> sessionId?.let(hub::undoSend)
                    PlusAction.SendNow ->
                        sessionId?.let { act(graph, scope, R.string.compose_sent_now) { hub.sendQueuedNow(it) } }
                    PlusAction.Background ->
                        sessionId?.let { id ->
                            act(graph, scope, R.string.compose_moved_to_background) { hub.moveToBackground(id) }
                        }
                }
            },
            onReadAloud = { on -> if (sessionId != null) playback?.setSessionPlayback(sessionId, on) },
            onDismiss = { plusOpen = false },
        )
    }
    val chipId = switching
    val shownChip = chipId?.let { id -> chips.firstOrNull { it.id == id } }
    if (chipId != null && shownChip != null) {
        PictureTextSheet(
            name = shownChip.name,
            picture = shownChip.picture,
            row = switchingRow,
            textOf = { hub.attachments.textOf(key, chipId) },
            onSwitch = { on ->
                scope.launch {
                    hub.attachments
                        .setReadAs(key, chipId, if (on) ReadAs.Text else ReadAs.Image)
                        ?.let { graph.notices.show(it) }
                }
            },
            onDismiss = { switching = null },
        )
    }
}

/** The message a new session begins with, on its way: what it says, what it waits for, and the way back. */
@Composable
internal fun FirstMessage(
    entry: OutboxEntry,
    online: Boolean,
    onRetry: () -> Unit,
    onTakeBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // One stumble of a connection that is there is no news.
    val waits = entry.attempts > if (online) 1 else 0
    PendingMessage(
        entry.text,
        entry.draftAttachmentIds.size + entry.inline.size,
        stringResource(if (waits) R.string.compose_first_waits else R.string.compose_first_starting),
        modifier.testTag(ComposerTags.FIRST_MESSAGE).padding(horizontal = 16.dp),
        lines = FIRST_MESSAGE_LINES,
        onRetry = onRetry.takeIf { waits },
        onTakeBack = onTakeBack.takeIf { waits && !entry.mayHaveArrived },
    )
}

/** Enough to know the message by, with the keyboard open and large text. */
private const val FIRST_MESSAGE_LINES = 5

private fun other(mode: TakeMode) = if (mode == TakeMode.Live) TakeMode.Batch else TakeMode.Live

/** The pictures the clipboard holds right now. */
private fun clipboardPictures(context: Context): List<Uri> {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    if (clipboard.primaryClipDescription?.hasMimeType("image/*") != true) return emptyList()
    val clip = clipboard.primaryClip ?: return emptyList()
    return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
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
                attachment.staged.file
                    .takeIf { it.contentType.startsWith("image/") }
                    ?.let { PictureBytes(it.bytes) },
            )
        is ComposerAttachment.Remote ->
            AttachmentChip(
                attachment.id,
                attachment.row.filename,
                ChipState.Ready,
                PictureReading.markOf(attachment.row),
                isPicture = PictureReading.canSwitch(attachment.row),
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
            SessionActionResult.Waiting -> context.getString(R.string.compose_send_now_waiting)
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
