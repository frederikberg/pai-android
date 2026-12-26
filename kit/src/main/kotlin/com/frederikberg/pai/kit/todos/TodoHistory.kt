package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoChange
import com.frederikberg.pai.contract.TodoChangesAnswer
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId

/** Why the history could not be read. */
enum class HistoryFailure { Offline, Refused }

/** Why a change could not be taken back. */
enum class UndoRefusal {
    /** Something it wrote was written again since. */
    Changed,

    /** It was taken back already. */
    Already,
    NotAllowed,
    Offline,
    Other,
}

data class TodoHistoryState(
    /** Newest first; null until they were read once. */
    val changes: List<TodoChange>? = null,
    val failure: HistoryFailure? = null,
    /** Where the older changes begin; null when there are none. */
    val olderBefore: Long? = null,
    val loadingOlder: Boolean = false,
    /** The change being taken back. */
    val undoing: String? = null,
    val refusals: Map<String, UndoRefusal> = emptyMap(),
)

/**
 * The history of one todo while its page is open: read from the server, never kept on the phone. [read] asks for the
 * changes before a point, [takeBack] undoes one and answers why it could not.
 */
class TodoHistory(
    private val read: suspend (beforeSeq: Long?) -> TodoChangesAnswer,
    private val takeBack: suspend (changeId: String) -> ApiError?,
) {
    private val _state = MutableStateFlow(TodoHistoryState())
    val state: StateFlow<TodoHistoryState> = _state.asStateFlow()

    /** Reads the newest changes again; older ones already read stay. */
    suspend fun load() {
        try {
            val answer = read(null)
            _state.update { now ->
                val edge = answer.changes.lastOrNull()?.seqLast
                val older = now.changes.orEmpty().filter { edge != null && it.seqLast < edge }
                now.copy(
                    changes = answer.changes + older,
                    olderBefore = if (older.isEmpty()) answer.nextBeforeSeq else now.olderBefore,
                    failure = null,
                )
            }
        } catch (e: ApiError) {
            // A todo the server does not have yet, added on this phone and not sent, has no history.
            if (e.statusCode == NOT_FOUND) {
                _state.update { it.copy(changes = emptyList(), failure = null) }
            } else {
                _state.update { it.copy(failure = failureOf(e)) }
            }
        }
    }

    suspend fun loadOlder() {
        val before = _state.value.olderBefore ?: return
        if (_state.value.loadingOlder) return
        _state.update { it.copy(loadingOlder = true, failure = null) }
        try {
            val answer = read(before)
            _state.update { now ->
                val known =
                    now.changes
                        .orEmpty()
                        .map { it.id }
                        .toSet()
                now.copy(
                    changes = now.changes.orEmpty() + answer.changes.filter { it.id !in known },
                    olderBefore = answer.nextBeforeSeq,
                    loadingOlder = false,
                )
            }
        } catch (e: ApiError) {
            _state.update { it.copy(loadingOlder = false, failure = failureOf(e)) }
        }
    }

    /** Takes [changeId] back; true when it went. */
    suspend fun undo(changeId: String): Boolean {
        if (_state.value.undoing != null) return false
        _state.update { it.copy(undoing = changeId, refusals = it.refusals - changeId) }
        val error = takeBack(changeId)
        if (error != null) {
            val refusal = refusalOf(error)
            _state.update { it.copy(undoing = null, refusals = it.refusals + (changeId to refusal)) }
            return false
        }
        _state.update { now ->
            now.copy(
                undoing = null,
                // An older page is not read again, so the line says it here.
                changes = now.changes?.map { if (it.id == changeId) it.copy(undoneBy = changeId) else it },
            )
        }
        load()
        return true
    }

    private fun failureOf(error: ApiError) =
        if (error.isTransient) HistoryFailure.Offline else HistoryFailure.Refused

    private fun refusalOf(error: ApiError): UndoRefusal =
        when {
            error.isTransient -> UndoRefusal.Offline
            error.isForbidden -> UndoRefusal.NotAllowed
            (error as? ApiError.Detail)?.code == "undo_conflict" -> UndoRefusal.Changed
            (error as? ApiError.Detail)?.code == "conflict" -> UndoRefusal.Already
            else -> UndoRefusal.Other
        }

    companion object {
        private const val NOT_FOUND = 404

        /** [changes] under the day they were made on in [zone], newest day first. */
        fun days(
            changes: List<TodoChange>,
            zone: ZoneId,
        ): List<Pair<LocalDate?, List<TodoChange>>> =
            changes.groupBy { dayOf(it, zone) }.toList()

        private fun dayOf(
            change: TodoChange,
            zone: ZoneId,
        ): LocalDate? =
            runCatching {
                OffsetDateTime
                    .parse(change.createdAt)
                    .atZoneSameInstant(zone)
                    .toLocalDate()
            }.getOrNull()
    }
}
