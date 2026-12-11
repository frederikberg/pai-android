package com.frederikberg.pai.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
 * refusal explained. Any part of the app shows one through [show]; [NoticeHost] draws them one at a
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

/** Draws [notices] as snackbars; mounted once, above the navigation. */
@Composable
fun NoticeHost(
    notices: Notices,
    modifier: Modifier = Modifier,
) {
    val host = remember { SnackbarHostState() }
    LaunchedEffect(notices) {
        notices.pending.collect { notice ->
            val result =
                host.showSnackbar(
                    message = notice.text,
                    actionLabel = notice.actionLabel,
                    duration = if (notice.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
            if (result == SnackbarResult.ActionPerformed) notice.onAction?.invoke()
        }
    }
    SnackbarHost(host, modifier)
}
