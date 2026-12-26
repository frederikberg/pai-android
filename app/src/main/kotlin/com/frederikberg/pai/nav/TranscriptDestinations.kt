package com.frederikberg.pai.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.AttachmentHandoff
import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.attachments.FileViewerScreen
import com.frederikberg.pai.attachments.PictureTexts
import com.frederikberg.pai.attachments.fetchForHandoff
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.transcript.AttachmentPaths
import com.frederikberg.pai.transcript.TranscriptRoute
import com.frederikberg.pai.transcript.transcripts
import com.frederikberg.pai.ui.PlaceholderScreen
import kotlinx.coroutines.launch

/** One session: its transcript, and a file it names. */
fun NavGraphBuilder.transcriptDestinations(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    composable<Route.Session> { entry -> TranscriptRoute(graph, connection, nav, entry.toRoute()) }
    composable<Route.FullText> { PlaceholderScreen(stringResource(R.string.transcript_full_text_title), nav::back) }
    composable<Route.TableViewer> { PlaceholderScreen(stringResource(R.string.transcript_table_title), nav::back) }
    composable<Route.FileViewer> { entry -> FileViewerRoute(graph, connection, nav, entry.toRoute()) }
}

@Composable
private fun FileViewerRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    route: Route.FileViewer,
) {
    val store = remember(route.sessionId) { graph.transcripts(connection).store(route.sessionId) }
    val source = remember(route.sessionId) { AttachmentSource { store.attachment(it) } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val failed = stringResource(R.string.transcript_file_failed)

    fun handOff(
        path: String,
        send: Boolean,
    ) {
        scope.launch {
            val body = fetchForHandoff(source, path) ?: return@launch graph.notices.show(failed)
            val file =
                AttachmentHandoff.write(context, body, AttachmentPaths.filename(path))
                    ?: return@launch graph.notices.show(failed)
            runCatching { context.startActivity(AttachmentHandoff.intent(context, file, body.contentType, send)) }
                .onFailure { graph.notices.show(failed) }
        }
    }
    FileViewerScreen(
        sessionId = route.sessionId,
        path = route.path,
        messageId = route.messageId,
        pictures = remember(route.sessionId) { store.pictures() },
        source = source,
        onOpenWith = { handOff(it, send = false) },
        onShare = { handOff(it, send = true) },
        onBack = nav::back,
        texts = PictureTexts(sent = store::readingOf, readNow = store::attachmentText),
    )
}
