package com.frederikberg.pai.todos.sheet

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentHandoff
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.attachments.FileViewerScreen
import com.frederikberg.pai.attachments.fetchForHandoff
import com.frederikberg.pai.contract.TodoAttachment
import com.frederikberg.pai.kit.api.getTodoAttachment
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.transcript.TranscriptPicture
import kotlinx.coroutines.launch

/** A file of a todo as the shared viewer names one: the id to fetch it by, then its name. */
private val TodoAttachment.path get() = "$id/$name"

private fun sourceOf(connection: Connection) =
    AttachmentSource { path -> connection.api.getTodoAttachment(path.substringBefore('/')) }

/** The todo's pictures on a page of their own, beginning with [shown]; a swipe steps through them. */
@Composable
internal fun TodoFileViewer(
    graph: AppGraph,
    connection: Connection,
    files: List<TodoAttachment>,
    shown: String,
    onClose: () -> Unit,
) {
    val file = files.firstOrNull { it.id == shown } ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pictures = files.filter { it.contentType.startsWith("image/") }

    fun hand(
        path: String,
        send: Boolean,
    ) {
        val picked = files.firstOrNull { it.path == path } ?: return
        scope.launch { handTodoFile(graph, connection, context, picked, send) }
    }
    OverSheet(onClose) {
        FileViewerScreen(
            sessionId = "todo",
            path = file.path,
            messageId = null,
            pictures = remember(pictures) { pictures.map { TranscriptPicture(null, it.path) } },
            source = remember(connection) { sourceOf(connection) },
            onOpenWith = { hand(it, send = false) },
            onShare = { hand(it, send = true) },
            onBack = onClose,
        )
    }
}

/** Fetches [file] and hands it to another app: to open it, or to [send] it on. */
internal suspend fun handTodoFile(
    graph: AppGraph,
    connection: Connection,
    context: Context,
    file: TodoAttachment,
    send: Boolean,
) {
    val body = fetchForHandoff(sourceOf(connection), file.path)
    val stored = body?.let { AttachmentHandoff.write(context, it, file.name) }
    val started =
        stored != null &&
            runCatching {
                context.startActivity(AttachmentHandoff.intent(context, stored, file.contentType, send))
            }.isSuccess
    if (!started) graph.notices.show(context.getString(R.string.todos_one_open_failed))
}
