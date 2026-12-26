package com.frederikberg.pai.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.frederikberg.pai.ui.kit.NoticeBoard
import com.frederikberg.pai.ui.kit.PaiSnackbarHost
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/** One message for the person, with at most one action ("Undo", "Retry"). */
data class Notice(
    val text: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
)

/**
 * The app's one line of words for the person: undo after an action, a retry after a failure, a
 * refusal explained. Any part of the app shows one through [show]; [NoticesOn] draws them one at a
 * time, in order, over whatever screen is open.
 */
class Notices {
    private val queue = Channel<Notice>(Channel.UNLIMITED)

    val pending: Flow<Notice> = queue.receiveAsFlow()

    fun show(
        text: String,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
    ) {
        queue.trySend(Notice(text, actionLabel, onAction))
    }
}

/** Shows [notices] on [board], one after the other, for as long as the app is on screen; [PaiSnackbarHost] draws them. */
@Composable
fun NoticesOn(
    board: NoticeBoard,
    notices: Notices,
) {
    LaunchedEffect(notices, board) {
        notices.pending.collect { notice ->
            val result =
                board.host.showSnackbar(
                    message = notice.text,
                    actionLabel = notice.actionLabel,
                    duration = if (notice.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) notice.onAction?.invoke()
        }
    }
}
