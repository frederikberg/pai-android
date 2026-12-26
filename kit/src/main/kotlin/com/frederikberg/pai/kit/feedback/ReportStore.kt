package com.frederikberg.pai.kit.feedback

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.kit.api.FeedbackFile
import com.frederikberg.pai.kit.api.postFeedback
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import java.util.Base64
import java.util.UUID

/** The report being written and the ones sent but not yet taken. */
data class ReportsState(
    val draft: Report,
    val queue: List<Report> = emptyList(),
    /** Whether what an earlier run left has been read; no field is shown before. */
    val restored: Boolean = false,
) {
    /** Something the person wrote has not reached the server: the dot on "Report a problem". */
    val waiting: Boolean get() = draft.isWorthKeeping || queue.isNotEmpty()
}

/** Reports begun somewhere this store does not write, to be taken over once. */
interface LeftBehind {
    fun read(): List<Report>

    fun forget()
}

/** What pressing Send came to. */
sealed interface SendOutcome {
    data object Sent : SendOutcome

    /** It stays on the phone and goes by itself once the server can be reached. */
    data object Kept : SendOutcome

    /** It is back in the draft, with the server's sentence or the spaces to choose from. */
    data object NeedsPerson : SendOutcome
}

/**
 * The problem reports of one sign-in, kept on the phone until the server has taken them: the draft as it is typed,
 * the files it carries, and the queue of sent ones that could not be delivered yet. A report keeps its id through
 * every try, so it arrives once however often it is sent.
 */
class ReportStore(
    private val scope: CoroutineScope,
    private val api: ApiClient,
    private val disk: DiskStore,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val leftBehind: LeftBehind? = null,
) {
    private val _state = MutableStateFlow(ReportsState(Report(newId())))
    val state: StateFlow<ReportsState> = _state.asStateFlow()

    private val _waiting = MutableStateFlow(false)
    val waiting: StateFlow<Boolean> = _waiting.asStateFlow()

    /** One delivery at a time, so a retry never runs beside the send it repeats. */
    private val delivering = Mutex()

    init {
        scope.launch {
            restore()
            launch { _state.map { it.waiting }.collect { _waiting.value = it } }
            launch {
                _state
                    .map { it.draft }
                    .distinctUntilChanged()
                    .conflate()
                    .collect { draft -> withContext(io) { disk.write(DRAFT, Report.serializer(), draft) } }
            }
            flush()
        }
    }

    private suspend fun restore() {
        val (draft, queue) =
            withContext(io) {
                disk.read(DRAFT, Report.serializer()) to disk.read(QUEUE, ListSerializer(Report.serializer()))
            }
        val kept = draft ?: _state.value.draft
        val old = withContext(io) { leftBehind?.read().orEmpty() }
        val merged = adopted(kept, old)
        // On disk before the old place is emptied, so the words are never nowhere.
        if (old.isNotEmpty()) {
            withContext(io) {
                disk.write(DRAFT, Report.serializer(), merged)
                leftBehind?.forget()
            }
        }
        _state.update { it.copy(draft = merged, queue = queue.orEmpty(), restored = true) }
    }

    /** One draft of what was kept and what was found: a single find into an empty draft stays the report it was. */
    private fun adopted(
        kept: Report,
        old: List<Report>,
    ): Report {
        if (old.isEmpty()) return kept
        val base = if (kept.isWorthKeeping) kept else old.first().copy(files = kept.files)
        val texts = (if (kept.isWorthKeeping) listOf(kept.text) else emptyList()) + old.map { it.text }
        return base.copy(text = texts.filter { it.isNotBlank() }.joinToString("\n\n"))
    }

    fun setText(text: String) = draft { it.copy(text = text, refusal = null) }

    /** The session the page was just opened from, if any; "Include this session" is on again for a new one. */
    fun setSession(sessionId: String?) =
        draft { if (it.sessionId == sessionId) it else it.copy(sessionId = sessionId, includeSession = true) }

    fun setIncludeSession(include: Boolean) = draft { it.copy(includeSession = include) }

    fun chooseSpace(namespace: String) = draft { it.copy(namespace = namespace) }

    /** Adds a file unless the report is full. A new picture of the screen replaces the one before. */
    suspend fun addFile(
        name: String,
        type: String,
        bytes: ByteArray,
        isScreen: Boolean = false,
    ) {
        val file = ReportFile(newId(), name, type, isScreen)
        keepBytes(file.id, bytes)
        val replaced =
            _state.value.draft.files
                .filter { isScreen && it.isScreen }
        draft {
            val others = it.files - replaced.toSet()
            when {
                others.size >= Report.MOST_FILES -> it
                isScreen -> it.copy(files = listOf(file) + others)
                else -> it.copy(files = others + file)
            }
        }
        forget(replaced + listOfNotNull(file.takeIf { it !in _state.value.draft.files }))
    }

    suspend fun removeFile(id: String) {
        val gone =
            _state.value.draft.files
                .filter { it.id == id }
        draft { it.copy(files = it.files - gone.toSet()) }
        forget(gone)
    }

    suspend fun bytes(id: String): ByteArray? =
        withContext(io) { disk.read(fileName(id), String.serializer())?.let { Base64.getDecoder().decode(it) } }

    /** Empties the draft. */
    suspend fun discard() {
        val gone = _state.value.draft.files
        _state.update { it.copy(draft = Report(newId())) }
        forget(gone)
    }

    /** Called when the page is left: a picture of the screen alone is not a draft. */
    suspend fun dropIfOnlyScreen() {
        if (!_state.value.draft.isWorthKeeping) discard()
    }

    /** Brings a report that waits for the person back into an empty draft. */
    fun reopen() {
        _state.update { state ->
            val back = state.queue.firstOrNull { it.needsPerson }
            if (back == null || state.draft.isWorthKeeping) {
                state
            } else {
                state.copy(draft = back, queue = state.queue - back)
            }
        }
        scope.launch { keepQueue() }
    }

    /** Sends the draft. The draft is empty from here on, unless the report comes back to it. */
    suspend fun send(sentAlong: String): SendOutcome {
        val report = _state.value.draft.copy(sentAlong = sentAlong, refusal = null, spaces = emptyList())
        _state.update { it.copy(draft = Report(newId()), queue = it.queue + report) }
        return deliverQueued(report)
    }

    /** Sends [text] with one file as a report of its own, beside whatever is being written. */
    suspend fun sendNote(
        text: String,
        fileName: String,
        content: String,
        sentAlong: String,
    ): SendOutcome {
        val file = ReportFile(newId(), fileName, "text/plain")
        keepBytes(file.id, content.toByteArray())
        val report = Report(newId(), text, listOf(file), sentAlong = sentAlong)
        _state.update { it.copy(queue = it.queue + report) }
        return deliverQueued(report)
    }

    /** Tries every report that waits for the network. */
    suspend fun flush() {
        _state.value.queue
            .filter { !it.needsPerson }
            .forEach { deliver(it.id) }
    }

    private suspend fun deliverQueued(report: Report): SendOutcome {
        keepQueue()
        val outcome = deliver(report.id)
        if (outcome == SendOutcome.NeedsPerson) reopen()
        return outcome
    }

    private suspend fun deliver(id: String): SendOutcome =
        delivering.withLock {
            var report = _state.value.queue.firstOrNull { it.id == id } ?: return@withLock SendOutcome.Sent
            // Each correction the server asks for is made once, so this ends.
            repeat(CORRECTIONS) {
                try {
                    post(report)
                    _state.update { state -> state.copy(queue = state.queue.filter { it.id != id }) }
                    keepQueue()
                    forget(report.files)
                    return@withLock SendOutcome.Sent
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    val next = corrected(report, e) ?: return@withLock SendOutcome.Kept
                    replace(next)
                    if (next.needsPerson) return@withLock SendOutcome.NeedsPerson
                    report = next
                }
            }
            SendOutcome.Kept
        }

    private suspend fun post(report: Report) {
        val files =
            report.files.mapNotNull { file ->
                bytes(file.id)?.let { FeedbackFile(file.name, file.type, it) }
            }
        api.postFeedback(report.sentSessionId, report.sentText, report.id, report.namespace, files)
    }

    /** What to make of a refusal: the report to try or to show next, or null to keep it as it is for later. */
    private fun corrected(
        report: Report,
        error: ApiError,
    ): Report? {
        val status = error.statusCode
        val spaces = if (status == CONFLICT) spacesOf(error) else emptyList()
        return when {
            error.isTransient || error.endsSession || status == null -> null
            spaces.isNotEmpty() -> {
                val own = spaces.filter { !it.shared }.singleOrNull()
                if (own != null && report.namespace != own.namespace) {
                    report.copy(namespace = own.namespace)
                } else {
                    report.copy(spaces = spaces)
                }
            }
            status == NOT_FOUND && report.sentSessionId != null -> report.copy(includeSession = false)
            status == NOT_FOUND && report.namespace != null -> report.copy(namespace = null)
            else -> report.copy(refusal = error.userMessage)
        }
    }

    private fun spacesOf(error: ApiError): List<ReportSpace> {
        val body = (error as? ApiError.Detail)?.body ?: return emptyList()
        return runCatching {
            val list = ContractJson.parseToJsonElement(body).jsonObject.getValue("namespaces")
            ContractJson.decodeFromJsonElement<List<ReportSpace>>(list)
        }.getOrDefault(emptyList())
    }

    private suspend fun replace(report: Report) {
        _state.update { state -> state.copy(queue = state.queue.map { if (it.id == report.id) report else it }) }
        keepQueue()
    }

    private fun draft(change: (Report) -> Report) = _state.update { it.copy(draft = change(it.draft)) }

    private suspend fun keepQueue() =
        withContext(io) { disk.write(QUEUE, ListSerializer(Report.serializer()), _state.value.queue) }

    private suspend fun keepBytes(
        id: String,
        bytes: ByteArray,
    ) = withContext(io) { disk.write(fileName(id), String.serializer(), Base64.getEncoder().encodeToString(bytes)) }

    private suspend fun forget(files: List<ReportFile>) =
        withContext(io) { files.forEach { disk.delete(fileName(it.id)) } }

    private fun fileName(id: String) = "file-$id"

    private companion object {
        const val DRAFT = "draft"
        const val QUEUE = "queue"
        const val CONFLICT = 409
        const val NOT_FOUND = 404
        const val CORRECTIONS = 3
    }
}
