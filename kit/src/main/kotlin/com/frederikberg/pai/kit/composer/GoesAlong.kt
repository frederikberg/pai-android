package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.api.listReports
import com.frederikberg.pai.kit.api.reopenOpenItem
import com.frederikberg.pai.kit.api.setReportArchived
import com.frederikberg.pai.kit.api.transferOpenItem
import com.frederikberg.pai.kit.api.transferReport
import com.frederikberg.pai.kit.drafts.DraftStore
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.openitems.AnswerLines
import com.frederikberg.pai.kit.openitems.OpenItemsStore
import com.frederikberg.pai.kit.openitems.TransferTarget
import com.frederikberg.pai.kit.openitems.isOpen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

/** The server calls behind what goes along with a new session, as an interface so a test can answer them. */
interface GoesAlongRemote {
    /** The reports that wait for the next new session. */
    suspend fun reports(): List<DynamicReport>

    suspend fun moveReport(
        id: String,
        to: ReportTransferTarget,
    )

    suspend fun moveItem(
        id: String,
        to: TransferTarget,
    ): OpenItem

    suspend fun reopenItem(id: String)

    suspend fun setArchived(
        id: String,
        archived: Boolean,
    )
}

class ApiGoesAlongRemote(
    private val api: ApiClient,
) : GoesAlongRemote {
    override suspend fun reports() = api.listReports(view = null, owner = "new").reports

    override suspend fun moveReport(
        id: String,
        to: ReportTransferTarget,
    ) {
        api.transferReport(id, to)
    }

    override suspend fun moveItem(
        id: String,
        to: TransferTarget,
    ) = api.transferOpenItem(id, to)

    override suspend fun reopenItem(id: String) {
        api.reopenOpenItem(id)
    }

    override suspend fun setArchived(
        id: String,
        archived: Boolean,
    ) {
        api.setReportArchived(id, archived)
    }
}

/** One thing that goes along: a report with everything in it, or a question of no report. */
data class Thing(
    val id: String,
    val isReport: Boolean,
)

data class GoesAlongState(
    val reports: List<DynamicReport> = emptyList(),
    /** Things on their way off, so they leave the screen with the press rather than with the answer. */
    val leaving: Set<String> = emptySet(),
    /** Goes up after every change made here, so a screen showing one of the things reads it again. */
    val revision: Int = 0,
)

/** What [GoesAlongStore.takeOff] did. */
data class TakenOff(
    /** Why some of it stayed, null when all of it left. */
    val refusal: String?,
    /** How many left: nothing to undo when none. */
    val count: Int,
    /** How many questions closed because the session they came from is gone. */
    val dismissed: Int,
    /** Puts back what left, with its answer lines; answers why it could not, if so. */
    val undo: suspend () -> String?,
)

/**
 * What goes along with the first message of the next new session: the reports and the free questions the person put
 * there. Nothing arrives by itself, everything there is shown with a way to take it off, and Undo puts it back with
 * its answer lines. Every change is tracked, so a first message can wait for it.
 */
class GoesAlongStore(
    private val remote: GoesAlongRemote,
    private val scope: CoroutineScope,
    private val drafts: DraftStore,
    private val items: OpenItemsStore,
    /** The session's row as this phone last read it. */
    private val session: (String) -> Session? = { null },
    /** The session types on offer, empty while unread. */
    private val types: () -> List<SessionType> = { emptyList() },
    /** A guest's space for the next ultra-fast chat. */
    private val chooseSpace: (String) -> Unit = {},
    refreshOn: Flow<Unit> = emptyFlow(),
) {
    private val mutableState = MutableStateFlow(GoesAlongState())
    val state: StateFlow<GoesAlongState> = mutableState.asStateFlow()

    private val reads = AtomicInteger()
    private var applied = 0
    private val changes = mutableSetOf<Job>()
    private val joining = HashMap<String, Deferred<String?>>()

    /** The folder this store put into the New Session draft, so that taking the thing off takes it out. */
    private var carried: String? = null

    init {
        scope.launch { refreshOn.collect { refresh() } }
    }

    suspend fun refresh() {
        readReports()
        items.refresh()
    }

    private suspend fun readReports() {
        val sequence = reads.incrementAndGet()
        val read =
            try {
                remote.reports()
            } catch (error: CancellationException) {
                throw error
            } catch (_: ApiError) {
                return
            }
        synchronized(this) {
            if (sequence < applied) return
            applied = sequence
            mutableState.update { it.copy(reports = read) }
        }
    }

    private suspend fun reread() {
        refresh()
        mutableState.update { it.copy(revision = it.revision + 1) }
    }

    private fun <T> tracked(block: suspend () -> T): Deferred<T> {
        val change = scope.async { block() }
        synchronized(changes) { changes += change }
        change.invokeOnCompletion { synchronized(changes) { changes -= change } }
        return change
    }

    /**
     * Whether something that goes along chose the new session's kind or folder. An ultra-fast chat is never
     * chosen by it.
     */
    val holdsChoices: Boolean get() {
        val draft = drafts.get(NEW_DRAFT_KEY)
        if (draft.sessionType == GuestSpaces.ULTRAFAST_TYPE) return false
        return busy || state.value.reports.isNotEmpty() || (carried != null && draft.workingDir == carried)
    }

    /** Whether something is on its way to the server that a first message could overtake. */
    val busy: Boolean get() = synchronized(changes) { changes.isNotEmpty() }

    /**
     * Returns once what goes along is on the server as the screen shows it. Answers what the composer says when
     * [required], which the message cannot go without, was refused, or when nothing answers in time.
     */
    suspend fun settled(required: Deferred<String?>? = null): String? {
        val pending = synchronized(changes) { changes.toList() }
        var refusal: String? = null
        val answered =
            withTimeoutOrNull(SETTLE_MS) {
                pending.joinAll()
                refusal = required?.await()
            }
        return if (answered == null) SILENT else refusal
    }

    /** The report goes along with the next new session's first message: one request however often it is asked. */
    fun join(report: DynamicReport): Deferred<String?> =
        synchronized(joining) {
            joining[report.id]?.takeIf { !it.isCompleted } ?: startJoin(report).also { joining[report.id] = it }
        }

    private fun startJoin(report: DynamicReport): Deferred<String?> {
        carryFolder(report.writerSessionId)
        startInSpaceOf(report.namespace)
        return tracked {
            try {
                remote.moveReport(report.id, ReportTransferTarget.NewSession)
                reread()
                null
            } catch (error: ApiError) {
                dropCarriedFolder()
                val why = if (error is ApiError.Transport) "no connection" else error.userMessage.trimEnd('.')
                "The report could not be added to your message ($why). Nothing was sent."
            }
        }
    }

    /**
     * A new session starts in the folder of the session the thing came from, unless the New Session draft already
     * holds text or a choice of the person's own. A closed environment's folder is not theirs to start in, and a
     * namespace session's folder comes with its type.
     */
    fun carryFolder(fromSessionId: String?) {
        val from = fromSessionId?.let(session) ?: return
        val folder = from.workingDir?.takeIf { it.isNotEmpty() } ?: return
        if (from.closedWorld || from.namespace != null) return
        val draft = drafts.get(NEW_DRAFT_KEY)
        if (draft.text.isNotEmpty() || draft.workingDir != null) return
        if (draft.sessionType != null && draft.sessionType != HOME_TYPE) return
        carried = folder
        drafts.selectWorkingDir(folder)
    }

    private fun dropCarriedFolder() {
        if (carried != null && drafts.get(NEW_DRAFT_KEY).workingDir == carried) drafts.selectWorkingDir(null)
        carried = null
    }

    /** A guest's new session is filed in one of their spaces, and only that space's things go along with it. */
    private fun startInSpaceOf(namespace: String?) {
        val slug = namespace ?: return
        val type = GuestSpaces.typeOf(slug)
        if (types().none { it.id == type }) return
        val chosen = drafts.get(NEW_DRAFT_KEY).sessionType
        if (chosen == GuestSpaces.ULTRAFAST_TYPE) {
            chooseSpace(slug)
        } else if (chosen != type) {
            drafts.selectSessionType(type)
        }
    }

    private fun itemsOf(thing: Thing): List<OpenItem> =
        items.state.value.slotItems
            .filter { if (thing.isReport) it.report?.id == thing.id else it.id == thing.id }

    private val draftText: String get() = drafts.get(NEW_DRAFT_KEY).text

    /**
     * Takes [things] off the message: a report then rests in no session and a question is back in the session it
     * came from, or both go to the session [to] names. Their answer lines leave the message at once; what the
     * server refuses is back on screen and in the text.
     */
    fun takeOff(
        things: List<Thing>,
        to: TransferTarget = TransferTarget.Nobody,
    ): Deferred<TakenOff> {
        val before = draftText
        val lines = AnswerLines.itemAnswers(before)
        val labels =
            things.associate { thing ->
                thing.id to
                    itemsOf(thing).mapNotNull { item -> item.label?.let { item.id to it } }
            }
        val gone = labels.values.flatten().map { it.second }
        drafts.rewriteText(
            NEW_DRAFT_KEY,
        ) { text -> gone.fold(text) { t, label -> AnswerLines.setting(label, null, t) } }
        val after = draftText
        mutableState.update { it.copy(leaving = it.leaving + things.map(Thing::id)) }

        /** The lines of [ids] back in the message, under the labels their items have now. */
        fun restore(ids: List<String>) {
            val now =
                items.state.value.items
                    .associate { it.id to it.label }
            val renamed =
                ids
                    .flatMap { labels[it].orEmpty() }
                    .mapNotNull { (id, label) -> now[id]?.let { label to it } }
                    .toMap()
            drafts.rewriteText(NEW_DRAFT_KEY) { text ->
                if (text == after && ids.size == things.size) {
                    AnswerLines.renaming(renamed, before)
                } else {
                    renamed.entries.fold(text) { t, (old, new) ->
                        lines[old]?.let { AnswerLines.setting(new, it, t) } ?: t
                    }
                }
            }
        }

        return tracked {
            val done = mutableListOf<Thing>()
            val reopen = mutableListOf<String>()
            var refusal: String? = null
            // One after the other: Undo gives the numbers out in the same order.
            for (thing in things) {
                try {
                    if (thing.isReport) {
                        remote.moveReport(thing.id, to.forReport())
                    } else if (remote.moveItem(thing.id, to).state == OpenItemState.Dismissed) {
                        reopen += thing.id
                    }
                    done += thing
                } catch (error: ApiError) {
                    refusal = refusal ?: error.userMessage
                }
            }
            val folder = carried
            if (done.isNotEmpty()) dropCarriedFolder()
            reread()
            if (done.size < things.size) restore(things.filter { it !in done }.map { it.id })
            mutableState.update { it.copy(leaving = it.leaving - things.map(Thing::id).toSet()) }
            TakenOff(refusal, done.size, reopen.size) { undo(done, reopen, folder, ::restore).await() }
        }
    }

    private fun undo(
        done: List<Thing>,
        reopen: List<String>,
        folder: String?,
        restore: (List<String>) -> Unit,
    ): Deferred<String?> =
        tracked {
            var refusal: String? = null
            val back = mutableListOf<String>()
            for (thing in done) {
                try {
                    if (thing.id in reopen) remote.reopenItem(thing.id)
                    if (thing.isReport) {
                        remote.moveReport(thing.id, ReportTransferTarget.NewSession)
                    } else {
                        remote.moveItem(thing.id, TransferTarget.NewSession)
                    }
                    back += thing.id
                } catch (error: ApiError) {
                    refusal = refusal ?: error.userMessage
                }
            }
            if (folder != null && back.isNotEmpty() && drafts.get(NEW_DRAFT_KEY).workingDir == null) {
                carried = folder
                drafts.selectWorkingDir(folder)
            }
            reread()
            restore(back)
            refusal
        }

    /**
     * Archiving takes a report off the message. Answers how to put it back, to be run after it left the archive
     * again; null when it was not going along.
     */
    suspend fun leaveForArchive(report: DynamicReport): TakenOff? =
        if (report.owner.kind == OpenItemOwnerKind.New && !report.archived) {
            takeOff(listOf(Thing(report.id, isReport = true))).await().takeIf { it.count > 0 }
        } else {
            null
        }

    /**
     * Moves a report somewhere else. Answers why it could not, else how to move it back: null where nothing can,
     * and for one put into the next new session, which the bar it was moved from says.
     */
    suspend fun moveReport(
        report: DynamicReport,
        to: TransferTarget,
    ): Moved {
        if (report.owner.kind == OpenItemOwnerKind.New) {
            val taken = takeOff(listOf(Thing(report.id, isReport = true)), to).await()
            return Moved(taken.refusal, taken.undo.takeIf { taken.count > 0 })
        }
        return tracked {
            try {
                remote.moveReport(report.id, to.forReport())
            } catch (error: ApiError) {
                return@tracked Moved(error.userMessage, null)
            }
            if (to == TransferTarget.NewSession) carryFolder(report.writerSessionId ?: report.owner.sessionId)
            reread()
            val back = report.owner.returning().takeIf { to != TransferTarget.NewSession }
            Moved(
                null,
                back?.let { origin ->
                    suspend {
                        tracked {
                            try {
                                remote.moveReport(report.id, origin.forReport())
                                null
                            } catch (error: ApiError) {
                                error.userMessage
                            }.also { reread() }
                        }.await()
                    }
                },
            )
        }.await()
    }

    /** How a move went: [refusal] says why it did not happen. */
    data class Moved(
        val refusal: String?,
        val undo: (suspend () -> String?)?,
    )

    private fun OpenItemOwner.returning(): TransferTarget? =
        TransferTarget.returningTo(this) ?: TransferTarget.Nobody.takeIf { kind == OpenItemOwnerKind.None }

    private fun TransferTarget.forReport(): ReportTransferTarget =
        when (this) {
            is TransferTarget.ToSession -> ReportTransferTarget.Session(sessionId)
            TransferTarget.NewSession -> ReportTransferTarget.NewSession
            TransferTarget.Nobody -> ReportTransferTarget.Nobody
        }

    companion object {
        /** How long a send waits for a change of what goes along before it gives up. */
        const val SETTLE_MS = 10_000L
        const val SILENT = "The server does not answer, so nothing was sent. Your text is still here."
        private const val HOME_TYPE = "home"
    }
}

/** What goes along with the next new session, of the space it will be filed in; [space] is null where there is no choice. */
data class GoingAlong(
    val reports: List<DynamicReport>,
    val questions: List<OpenItem>,
) {
    val things: List<Thing>
        get() = reports.map { Thing(it.id, isReport = true) } + questions.map { Thing(it.id, isReport = false) }

    companion object {
        fun of(
            state: GoesAlongState,
            slot: List<OpenItem>,
            space: String?,
        ) = GoingAlong(
            state.reports.filter { it.id !in state.leaving && (space == null || it.namespace == space) },
            slot.filter {
                it.isOpen &&
                    it.report == null &&
                    it.id !in state.leaving &&
                    (space == null || it.namespace == space)
            },
        )
    }
}
