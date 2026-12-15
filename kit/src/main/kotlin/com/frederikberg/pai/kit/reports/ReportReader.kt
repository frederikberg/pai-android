package com.frederikberg.pai.kit.reports

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Which way the reader moves along the list: `Newer` is the row above, `Older` the row below. */
enum class ReportPagingDirection { Newer, Older }

/** Where the reader goes after the current report leaves the path. */
sealed interface ReportRemoval {
    data class Advance(
        val to: String,
        val direction: ReportPagingDirection,
    ) : ReportRemoval

    /** Nothing is left on either side: back to the list. */
    data object Exhausted : ReportRemoval
}

/**
 * The list a report was opened from: the rows in the order shown and the view they were shown in. A report
 * opened from a link or a session has none, and pages nowhere.
 */
data class ReportPath(
    val rows: List<String>,
    val view: ReportListView,
)

/** The reader's place on its path: what is on screen, what the path still holds, and the way last moved. */
data class ReportPosition(
    val currentId: String,
    /** The rows still on the path, in list order. */
    val rows: List<String>,
    val view: ReportListView?,
    val hasPath: Boolean,
    val lastDirection: ReportPagingDirection,
) {
    val olderId: String? get() = neighbour(ReportPagingDirection.Older)
    val newerId: String? get() = neighbour(ReportPagingDirection.Newer)

    fun neighbour(direction: ReportPagingDirection): String? {
        val index = rows.indexOf(currentId)
        if (index < 0) return null
        return rows.getOrNull(if (direction == ReportPagingDirection.Older) index + 1 else index - 1)
    }
}

/**
 * The reader's position in the list it pages through. The path is the list as it was shown when the report
 * was opened, held by identity. Rows leave it only through the reader (archive, delete, a read report left in
 * the Unread view) and come back on an undo in their old place; nothing the list does afterwards moves the pager.
 */
class ReportPagingStore(
    openedId: String,
    path: ReportPath?,
) {
    private val order: List<String> = path?.rows?.takeIf { openedId in it }.orEmpty()
    private val removed = mutableSetOf<String>()
    private val view: ReportListView? = path?.view
    private var currentId = openedId
    private var lastDirection = ReportPagingDirection.Older

    private val mutablePosition = MutableStateFlow(snapshot())
    val position: StateFlow<ReportPosition> = mutablePosition.asStateFlow()

    private fun rows(): List<String> = order.filter { it !in removed || it == currentId }

    private fun snapshot() = ReportPosition(currentId, rows(), view, order.isNotEmpty(), lastDirection)

    private fun publish() {
        mutablePosition.value = snapshot()
    }

    /** The pager settled on a neighbour; [dropLeft] takes the report just left off the path. Answers whether the current report changed. */
    fun move(
        direction: ReportPagingDirection,
        dropLeft: Boolean = false,
    ): Boolean {
        val target = snapshot().neighbour(direction) ?: return false
        if (dropLeft) removed += currentId
        currentId = target
        lastDirection = direction
        publish()
        return true
    }

    /** The reader took [id] off the path. Removing the current report advances in the last direction paged, falling back to the other side. */
    fun remove(id: String): ReportRemoval? {
        if (id != currentId) {
            removed += id
            publish()
            return null
        }
        val here = snapshot()
        val target = autoAdvanceTarget(here.olderId, here.newerId, lastDirection)
        removed += id
        if (target == null) {
            publish()
            return ReportRemoval.Exhausted
        }
        val direction = if (target == here.olderId) ReportPagingDirection.Older else ReportPagingDirection.Newer
        currentId = target
        publish()
        return ReportRemoval.Advance(target, direction)
    }

    /** An undone removal: the report is on the path again, in its old place. */
    fun restore(id: String) {
        removed -= id
        publish()
    }

    companion object {
        /** After a removal of the current report: the neighbour in the last direction paged, else the other side, else null. */
        fun autoAdvanceTarget(
            older: String?,
            newer: String?,
            lastDirection: ReportPagingDirection,
        ): String? =
            when (lastDirection) {
                ReportPagingDirection.Older -> older ?: newer
                ReportPagingDirection.Newer -> newer ?: older
            }
    }
}

/**
 * The reader of the Reports app: the report on screen, the ones either side of it on the path it was opened
 * from, and what moving between them does to each. One [ReportViewerStore] per report, made on first need and
 * kept while the reader is open, so paging back finds the report as it was left.
 *
 * Rules of the path: archive, unarchive in the Archive view and delete take the report off it and move on in
 * the direction last paged; in the Unread view a report left while read drops off it; mark unread keeps it.
 */
class ReportReader(
    openedId: String,
    path: ReportPath?,
    private val scope: CoroutineScope,
    private val makeStore: (String) -> ReportViewerStore,
) {
    val paging = ReportPagingStore(openedId, path)
    val position: StateFlow<ReportPosition> get() = paging.position

    private val stores = mutableMapOf<String, ReportViewerStore>()
    private val preparing = mutableSetOf<String>()

    /** The store of the report on screen. */
    val current: ReportViewerStore get() = store(position.value.currentId)

    /** The store of [id], made (not loaded) on first need. */
    fun store(id: String): ReportViewerStore = synchronized(stores) { stores.getOrPut(id) { makeStore(id) } }

    /** Loads [id]'s report and page once. */
    suspend fun prepare(id: String) {
        val store = store(id)
        val fresh =
            synchronized(preparing) {
                store.state.value.let { it.report == null && it.error == null } &&
                    preparing.add(id)
            }
        if (!fresh) return
        try {
            store.load()
        } finally {
            synchronized(preparing) { preparing -= id }
        }
    }

    /** Fetches the reports and pages either side of the current one, the nearest first, so a swipe finds them ready. */
    suspend fun prepareNeighbours() {
        val here = position.value
        val at = here.rows.indexOf(here.currentId)
        if (at < 0) return
        for (step in 1..PREFETCH_DEPTH) {
            for (index in listOf(at + step, at - step)) here.rows.getOrNull(index)?.let { prepare(it) }
        }
    }

    /**
     * The pager settled on the neighbour in [direction]: the report left is left (its time on screen recorded in
     * the background), the new one counts as opened. Answers whether the current report changed.
     */
    fun move(direction: ReportPagingDirection): Boolean {
        val leaving = current
        if (position.value.neighbour(direction) == null) return false
        val drop =
            position.value.view == ReportListView.Unread &&
                leaving.state.value.report
                    ?.unread == false
        paging.move(direction, dropLeft = drop)
        scope.launch { leaving.leave() }
        current.appeared()
        return true
    }

    /** The report on screen left the path (archived, unarchived in the Archive view, deleted): where the reader goes now. */
    fun removeCurrent(): ReportRemoval {
        val leaving = current
        val removal = paging.remove(leaving.reportId) ?: ReportRemoval.Exhausted
        scope.launch { leaving.leave() }
        if (removal is ReportRemoval.Advance) current.appeared()
        return removal
    }

    /** Every store's report as last read, for the list to take over when the reader closes. */
    val reports get() = synchronized(stores) { stores.values.mapNotNull { it.state.value.report } }

    /** Every store, for leaving the screen. */
    val all get() = synchronized(stores) { stores.values.toList() }

    private companion object {
        const val PREFETCH_DEPTH = 2
    }
}
