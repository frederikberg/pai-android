package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportFormat
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemState
import com.frederikberg.pai.contract.ReportItem
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.api.deleteReport
import com.frederikberg.pai.kit.api.dismissOpenItem
import com.frederikberg.pai.kit.api.getReport
import com.frederikberg.pai.kit.api.getReportPage
import com.frederikberg.pai.kit.api.markReportRead
import com.frederikberg.pai.kit.api.markReportUnread
import com.frederikberg.pai.kit.api.pickOpenItem
import com.frederikberg.pai.kit.api.putReportVote
import com.frederikberg.pai.kit.api.recordReportViewed
import com.frederikberg.pai.kit.api.reopenOpenItem
import com.frederikberg.pai.kit.api.setReportArchived
import com.frederikberg.pai.kit.api.todoOpenItem
import com.frederikberg.pai.kit.drafts.DraftLines
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.openitems.AnswerLines
import com.frederikberg.pai.kit.openitems.OpenItemDraftState
import com.frederikberg.pai.kit.openitems.PickSaver
import com.frederikberg.pai.kit.openitems.draftKey
import com.frederikberg.pai.kit.openitems.isOpen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** The server calls the viewer needs, as an interface so a test can answer them. */
interface ReportViewerRemote {
    suspend fun get(id: String): DynamicReport

    suspend fun page(id: String): String

    suspend fun markRead(
        id: String,
        version: Int,
        blocks: List<String>?,
    ): DynamicReport

    suspend fun markUnread(id: String): DynamicReport

    suspend fun viewed(
        id: String,
        seconds: Int,
        version: Int?,
        progress: Double?,
    )

    suspend fun vote(
        id: String,
        key: String,
        value: Int,
    ): ReportItem

    suspend fun setArchived(
        id: String,
        archived: Boolean,
    ): DynamicReport

    suspend fun delete(id: String)

    suspend fun pick(
        itemId: String,
        pick: String?,
    ): OpenItem

    suspend fun todo(itemId: String): OpenItem

    suspend fun dismiss(itemId: String): OpenItem

    suspend fun reopen(itemId: String): OpenItem
}

class ApiReportViewerRemote(
    private val api: ApiClient,
) : ReportViewerRemote {
    override suspend fun get(id: String) = api.getReport(id)

    override suspend fun page(id: String) = api.getReportPage(id)

    override suspend fun markRead(
        id: String,
        version: Int,
        blocks: List<String>?,
    ) = api.markReportRead(id, version, blocks)

    override suspend fun markUnread(id: String) = api.markReportUnread(id)

    override suspend fun viewed(
        id: String,
        seconds: Int,
        version: Int?,
        progress: Double?,
    ) = api.recordReportViewed(id, seconds, version, progress)

    override suspend fun vote(
        id: String,
        key: String,
        value: Int,
    ) = api.putReportVote(id, key, value)

    override suspend fun setArchived(
        id: String,
        archived: Boolean,
    ) = api.setReportArchived(id, archived)

    override suspend fun delete(id: String) = api.deleteReport(id)

    override suspend fun pick(
        itemId: String,
        pick: String?,
    ) = api.pickOpenItem(itemId, pick)

    override suspend fun todo(itemId: String) = api.todoOpenItem(itemId)

    override suspend fun dismiss(itemId: String) = api.dismissOpenItem(itemId)

    override suspend fun reopen(itemId: String) = api.reopenOpenItem(itemId)
}

/** Where the reader was in each report, for as long as the app stays loaded. */
class ReportPositions {
    private val y = ConcurrentHashMap<String, Double>()

    operator fun get(reportId: String): Double? = y[reportId]

    operator fun set(
        reportId: String,
        value: Double,
    ) {
        y[reportId] = value
    }
}

/** Who owns a report, as its bar draws it. */
enum class ReportOwnerState {
    /** A session that is running: its composer sits under the page. */
    Live,

    /** A session that takes no message from here: Resume brings it back in place. */
    Closed,

    /** The New Session screen's next session. */
    Slot,
    Nobody,
}

/** What the viewer draws: one report, its page and the owner's draft the items' lines are read from. */
data class ReportViewerState(
    val reportId: String,
    val viewerIsGuest: Boolean,
    val report: DynamicReport? = null,
    /** The page's HTML once fetched. */
    val pageHtml: String? = null,
    val error: String? = null,
    /** A line for the foot of the screen: a read-only page, a guest's report opened by the owner, or a refusal. */
    val notice: String? = null,
    val isDeleted: Boolean = false,
    /** Whether the owner session can be opened by this reader; known before the page is. */
    val ownerLoads: Boolean = false,
    /** The text of every draft this phone holds, by draft key. */
    val draftTexts: Map<String, String> = emptyMap(),
) {
    /** A page published before the report kit: shown as stored, read-only. */
    val isReadOnlyPage: Boolean get() = report?.format == DynamicReportFormat.Page

    /** A report of a guest's namespace opened by the owner: shown, never answered, no bar. */
    val isForeign: Boolean get() = !viewerIsGuest && report?.namespace != null

    val isReadOnly: Boolean get() = isReadOnlyPage || isForeign

    /** The report's open items in reading order. */
    val openItems: List<OpenItem>
        get() =
            report
                ?.items
                .orEmpty()
                .filter { it.present }
                .mapNotNull { it.item }
                .filter { it.isOpen }

    /** The line the owner's message holds for [item], null when it holds none. */
    fun lineOf(item: OpenItem): String? {
        val label = item.label ?: return null
        val text = item.owner.draftKey?.let(draftTexts::get) ?: return null
        return AnswerLines.itemAnswers(text)[label]
    }

    fun addToMessage(canWrite: Boolean): AddToMessage = AddToMessage.of(openItems, ::lineOf, canWrite)

    /** Every item's state as the page should draw it now. */
    val itemStates: Map<String, ReportItemState>
        get() {
            val current = report
            if (current == null || isReadOnly) return emptyMap()
            return current.items.orEmpty().filter { it.present }.associate { entry ->
                val item = entry.item
                entry.key to
                    if (item == null) {
                        ReportItemState(kind = entry.kind.raw, state = OpenItemState.Open.raw, vote = entry.vote)
                    } else {
                        ReportItemState(
                            kind = item.kind.raw,
                            state = item.state.raw,
                            label = item.label,
                            answer = item.answer,
                            pick = item.pick.takeIf { item.isOpen },
                            vote = entry.vote,
                            inMessage = OpenItemDraftState.of(item, ::lineOf) != OpenItemDraftState.None,
                            at = item.resolvedAt,
                            movedTo = item.movedTo?.sessionTitle,
                        )
                    }
            }
        }

    /** The `items` message for the current state; the page is sent it whenever it changes. */
    val itemsMessage: String get() = ReportProtocol.itemsMessage(itemStates)
}

/**
 * One report on screen: its page, its items, its owner. A tap on an answer in the page stores the pick on
 * the item; Add to message writes the picked items' lines into the owner's draft, which the reader sends
 * themselves. The host side of [ReportProtocol].
 *
 * The view owns the web view and hands this store every message the page posts ([receive]); what the
 * store answers is handed back for the view to deliver, so nothing here needs a web view.
 */
class ReportViewerStore(
    val reportId: String,
    private val remote: ReportViewerRemote,
    private val drafts: DraftLines,
    private val scope: CoroutineScope,
    private val pickSaver: PickSaver,
    private val positions: ReportPositions = ReportPositions(),
    viewerIsGuest: Boolean = true,
    /** Whether the session with this id can be opened by this reader. */
    private val sessionLoads: suspend (String) -> Boolean = { false },
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutableState = MutableStateFlow(ReportViewerState(reportId, viewerIsGuest))
    val state: StateFlow<ReportViewerState> = mutableState.asStateFlow()

    /** Posts a message to the page outside a reply: `items`, `failed`. Set by whoever owns the web view. */
    @Volatile var deliver: ((String) -> Unit)? = null

    /** An arrow key pressed in the page. Set by whoever pages between reports. */
    @Volatile var onNav: ((ReportNavDirection) -> Unit)? = null

    @Volatile private var blocks: List<String>? = null

    @Volatile private var shownSince: Long? = null

    /** The furthest share of the page the reader reached since it appeared. */
    @Volatile private var furthestProgress: Double? = null

    @Volatile private var markedRead = false

    /** Whether the last read the server took carried the page's block fingerprints. */
    @Volatile private var readWithBlocks = false

    init {
        scope.launch { drafts.texts.collect { texts -> mutableState.update { it.copy(draftTexts = texts) } } }
    }

    private val report: DynamicReport? get() = state.value.report

    /** Fetches the report and its page, with the token, so the web view that shows it never holds one. */
    suspend fun load() {
        mutableState.update { it.copy(error = null) }
        try {
            val (loaded, html) =
                coroutineScope {
                    val row = async { remote.get(reportId) }
                    val page = async { remote.page(reportId) }
                    row.await() to page.await()
                }
            val notice =
                when {
                    loaded.format == DynamicReportFormat.Page -> READ_ONLY_PAGE
                    !state.value.viewerIsGuest && loaded.namespace != null -> FOREIGN
                    else -> null
                }
            mutableState.update {
                it.copy(report = withPendingPicks(loaded), notice = notice ?: it.notice, pageHtml = html)
            }
            loaded.owner.sessionId?.let { id -> mutableState.update { it.copy(ownerLoads = sessionLoads(id)) } }
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            val text =
                if (error.statusCode == 404) "This report does not exist, or is not yours." else error.userMessage
            mutableState.update { it.copy(error = text) }
        }
    }

    /** Reads the report again for its items and owner; the page is read again only when the body changed. */
    suspend fun refresh() {
        val before = report ?: return
        val current =
            try {
                remote.get(reportId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: ApiError) {
                return
            }
        mutableState.update { it.copy(report = withPendingPicks(current)) }
        current.owner.sessionId?.let { id -> mutableState.update { it.copy(ownerLoads = sessionLoads(id)) } }
        if (current.version != before.version) {
            val html =
                try {
                    remote.page(reportId)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: ApiError) {
                    return
                }
            markedRead = false
            readWithBlocks = false
            blocks = null
            mutableState.update { it.copy(pageHtml = html) }
        }
    }

    /** The owner as the bar draws it; [session] is the owner session as the session list holds it, which follows a resume live. */
    fun ownerState(
        session: Session?,
        takesNoMessage: (Session) -> Boolean,
    ): ReportOwnerState {
        val owner = report?.owner ?: return ReportOwnerState.Nobody
        return when (owner.kind) {
            OpenItemOwnerKind.Session ->
                if (session?.let(takesNoMessage) ?: owner.isClosed) ReportOwnerState.Closed else ReportOwnerState.Live
            OpenItemOwnerKind.New -> ReportOwnerState.Slot
            else -> ReportOwnerState.Nobody
        }
    }

    /**
     * What the page posted, as JSON. Answers the JSON of the message to deliver to the page, if any: the
     * `init` that answers `ready`. Writes are answered once the server has them.
     */
    fun receive(json: String): String? {
        val current = report ?: return null
        val message = ReportProtocol.parse(json) ?: return null
        val readOnly = state.value.isReadOnly
        when (message) {
            ReportPageMessage.Ready ->
                return ReportProtocol.initMessage(state.value.itemStates, current.seen, positions[reportId])
            is ReportPageMessage.Position -> {
                positions[reportId] = message.y
                message.progress?.let { share -> furthestProgress = maxOf(furthestProgress ?: 0.0, share) }
            }
            is ReportPageMessage.Blocks -> {
                blocks = message.blocks
                // The fingerprints come once the page has drawn, after the read that opening counted: a second read keeps them.
                if (markedRead && !readWithBlocks) scope.launch { markReadNow() }
            }
            is ReportPageMessage.Nav -> onNav?.invoke(message.direction)
            is ReportPageMessage.Pick -> if (!readOnly) scope.launch { pick(message.key, message.answer) }
            is ReportPageMessage.Vote -> if (!readOnly) scope.launch { vote(message.key, message.value) }
            is ReportPageMessage.Act ->
                if (!readOnly) {
                    scope.launch {
                        write(message.key) { id ->
                            when (message.action) {
                                // The words in the open Other field go with the todo, even when their pick is still on its way.
                                ReportItemAction.Todo -> {
                                    message.note?.takeIf { it.isNotBlank() }?.let { remote.pick(id, it) }
                                    remote.todo(id)
                                }
                                ReportItemAction.Dismiss -> remote.dismiss(id)
                                ReportItemAction.Reopen -> remote.reopen(id)
                            }
                        }
                    }
                }
        }
        return null
    }

    /** Writes the line of every picked item into the owner's draft; a line already there is rewritten where it stands. */
    fun addToMessage() {
        val items = state.value.openItems
        val key = report?.owner?.draftKey ?: return
        drafts.rewrite(key) { text -> AddToMessage.apply(items, text) }
    }

    /** A write on the open item behind [key]; the page hears the item's new state, or why it was not taken. */
    private suspend fun write(
        key: String,
        change: suspend (String) -> OpenItem,
    ) {
        val item = currentItem(key) ?: return fail(key, NO_ANSWER)
        try {
            setItem(key, change(item.id))
            deliver?.invoke(state.value.itemsMessage)
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            fail(key, error.userMessage.ifBlank { NOT_SAVED })
        }
    }

    /**
     * A tapped option or the words under Other: kept and sent again until the server has them. While it is
     * on its way the page shows the pick with a line saying it is not saved yet; the saved item takes that line away.
     */
    private suspend fun pick(
        key: String,
        answer: String?,
    ) {
        val item = currentItem(key) ?: return fail(key, NO_ANSWER)
        try {
            val saved =
                pickSaver.save(item.id, answer) {
                    currentItem(key)?.let { waiting ->
                        setItem(key, waiting.copy(pick = answer))
                        deliver?.invoke(ReportProtocol.failedMessage(key, "Not saved yet: trying again."))
                    }
                }
            setItem(key, saved)
            deliver?.invoke(state.value.itemsMessage)
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            fail(key, error.userMessage.ifBlank { NOT_SAVED })
        }
    }

    private suspend fun vote(
        key: String,
        value: Int,
    ) {
        try {
            val updated = remote.vote(reportId, key, value)
            replace(key) { it.copy(vote = updated.vote, updatedAt = updated.updatedAt) }
            deliver?.invoke(state.value.itemsMessage)
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            fail(key, error.userMessage.ifBlank { NOT_SAVED })
        }
    }

    private fun fail(
        key: String,
        text: String,
    ) {
        deliver?.invoke(ReportProtocol.failedMessage(key, text))
    }

    private fun currentItem(key: String): OpenItem? = report?.items?.firstOrNull { it.key == key && it.present }?.item

    private fun setItem(
        key: String,
        item: OpenItem,
    ) = replace(key) { it.copy(item = item) }

    private fun replace(
        key: String,
        change: (ReportItem) -> ReportItem,
    ) = mutableState.update { state ->
        val current = state.report ?: return@update state
        state.copy(
            report = current.copy(items = current.items?.map { if (it.key == key) change(it) else it }),
        )
    }

    /** The report with every pick still on its way laid over the server's version of its items. */
    private fun withPendingPicks(report: DynamicReport): DynamicReport {
        val items = report.items ?: return report
        return report.copy(
            items =
                items.map { entry ->
                    val item = entry.item
                    val pending = if (item != null && item.isOpen) pickSaver.pending(item.id) else null
                    if (item != null && pending != null) entry.copy(item = item.copy(pick = pending.text)) else entry
                },
        )
    }

    // region Reading

    /** The report is on screen: opening it marks it read at once, and its time on screen counts from now. */
    fun appeared() {
        shownSince = clock()
        furthestProgress = null
        scope.launch { markRead() }
    }

    /** The report left the screen, or the app went to the background: the time it was on screen is recorded. */
    suspend fun leave() {
        shownSince?.let { since ->
            shownSince = null
            val seconds = ((clock() - since) / MILLIS).toInt()
            if (seconds >= 1) {
                try {
                    remote.viewed(reportId, minOf(seconds, MAX_SECONDS), report?.version, furthestProgress)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: ApiError) {
                    // A time on screen that was not recorded is not worth a word to the reader.
                }
            }
        }
        markRead()
    }

    private suspend fun markRead() {
        val current = report
        if (markedRead || current == null) return
        markedRead = true
        try {
            val sentBlocks = blocks
            val updated = remote.markRead(reportId, current.version, sentBlocks)
            readWithBlocks = sentBlocks != null
            mutableState.update { state ->
                state.copy(
                    report =
                        state.report?.copy(
                            unread = updated.unread,
                            readAt = updated.readAt,
                            openItems = updated.openItems,
                        ),
                )
            }
        } catch (error: CancellationException) {
            markedRead = false
            throw error
        } catch (error: ApiError) {
            markedRead = false
        }
    }

    /** Mark read from the menu, after a mark unread. */
    suspend fun markReadNow() {
        markedRead = false
        markRead()
    }

    suspend fun markUnread(): Boolean =
        attempt("The report could not be marked unread.") {
            val updated = remote.markUnread(reportId)
            mutableState.update { it.copy(report = it.report?.copy(unread = updated.unread, readAt = updated.readAt)) }
            markedRead = true
        }

    /** Into the archive or out of it; answers whether the server took it. */
    suspend fun setArchived(archived: Boolean): Boolean =
        attempt("The report could not be moved.") {
            val updated = remote.setArchived(reportId, archived)
            mutableState.update { it.copy(report = it.report?.copy(archived = updated.archived)) }
        }

    /** Deletes the report for good; answers whether it is gone. */
    suspend fun delete(): Boolean =
        attempt("The report could not be deleted.") {
            remote.delete(reportId)
            mutableState.update { it.copy(isDeleted = true) }
        }

    fun dismissNotice() = mutableState.update { it.copy(notice = null) }

    private suspend fun attempt(
        fallback: String,
        call: suspend () -> Unit,
    ): Boolean =
        try {
            call()
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: ApiError) {
            val text = if (error is ApiError.Decoding) fallback else error.userMessage.ifBlank { fallback }
            mutableState.update { it.copy(notice = text) }
            false
        }

    // endregion

    private companion object {
        const val READ_ONLY_PAGE = "This report is read-only: answers given in it are not kept or sent."
        const val FOREIGN = "This is a guest's report: you can read it, not answer or send from it."
        const val NO_ANSWER = "This item takes no answer here."
        const val NOT_SAVED = "That could not be saved."
        const val MILLIS = 1000
        const val MAX_SECONDS = 86_400
    }
}
