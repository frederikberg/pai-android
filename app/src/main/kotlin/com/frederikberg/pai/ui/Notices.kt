package com.frederikberg.pai.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.frederikberg.pai.ui.kit.NoticeBoard
import com.frederikberg.pai.ui.kit.PaiSnackbarHost
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

/** One message for the person, with at most one action ("Undo", "Retry"). */
data class Notice(
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    /** Stays as long as one with an action: the only trace of something that took the person a while. */
    val lasting: Boolean = false,
)

/**
 * The app's one line of words for the person: undo after an action, a retry after a failure, a
 * refusal explained. Any part of the app shows one through [show]; [NoticesOn] draws them over whatever screen is
 * open.
 */
class Notices {
    private val queue = Channel<Notice>(Channel.UNLIMITED)

    val pending: Flow<Notice> = queue.receiveAsFlow()

    fun show(
        text: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) = show(Notice(text, actionLabel, onAction))

    fun show(notice: Notice) {
        queue.trySend(notice)
    }
}

/**
 * Shows [notices] on [board] for as long as the app is on screen; [PaiSnackbarHost] draws them. A new one takes the
 * place of the one before, so Undo always belongs to what was done last, once that has been up long enough to be read.
 */
@Composable
fun NoticesOn(
    board: NoticeBoard,
    notices: Notices,
) {
    LaunchedEffect(notices, board) {
        var showing: Job? = null
        notices.pending.collect { notice ->
            showing?.cancelAndJoin()
            showing = launch { board.show(notice) }
            delay(READABLE_MS)
        }
    }
}

private suspend fun NoticeBoard.show(notice: Notice) {
    val result =
        host.showSnackbar(
            message = notice.text,
            actionLabel = notice.actionLabel,
            duration =
                if (notice.actionLabel != null || notice.lasting) SnackbarDuration.Long else SnackbarDuration.Short,
        )
    if (result == SnackbarResult.ActionPerformed) notice.onAction?.invoke()
}

private const val READABLE_MS = 1_000L
