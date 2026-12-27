package com.frederikberg.pai.share

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.NotDrivable
import com.frederikberg.pai.composer.PickedFiles
import com.frederikberg.pai.composer.PictureBytes
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.kit.api.getTodosMe
import com.frederikberg.pai.kit.api.listSessions
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.drafts.PickedFile
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.session.SessionState
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.kit.todos.createShared
import com.frederikberg.pai.kit.todos.sharedTodoTitle
import com.frederikberg.pai.settings.sleepStore
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.theme.PaiTheme
import kotlinx.coroutines.launch

/**
 * Receives what another app shares into PAI. For a session, text goes below what the draft holds, files go onto that
 * draft as attachments, and the session opens with them in its message box; a todo is created on the spot.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val graph = (application as PaiApp).currentGraph()
        val text = sharedText(intent)
        val uris = sharedUris(intent)
        setContent { PaiTheme { Share(graph, text, uris) } }
    }

    @Composable
    private fun Share(
        graph: AppGraph,
        text: String?,
        uris: List<Uri>,
    ) {
        val signIn by graph.session.state.collectAsState()
        val connection = (signIn as? SessionState.SignedIn)?.connection
        val scope = rememberCoroutineScope()
        val title = rememberTextFieldState(sharedTodoTitle(text))
        var way by rememberSaveable { mutableStateOf(ShareWay.NewSession) }
        var session by rememberSaveable { mutableStateOf<String?>(null) }
        var list by rememberSaveable { mutableStateOf<String?>(null) }
        var error by rememberSaveable { mutableStateOf<String?>(null) }
        var sessions by remember { mutableStateOf<List<ShareTarget>?>(null) }
        var lists by remember { mutableStateOf(emptyList<ShareTarget>()) }
        var working by remember { mutableStateOf(false) }
        val files by produceState<List<PickedFile>?>(null, uris) {
            value = PickedFiles.read(this@ShareActivity, uris)
            if (value.orEmpty().size < uris.size) error = getString(R.string.compose_share_unreadable)
        }
        LaunchedEffect(connection) {
            if (connection == null) return@LaunchedEffect
            try {
                sessions =
                    connection.api
                        .listSessions(limit = SESSION_LIMIT)
                        .sessions
                        .filter { NotDrivable.of(it).let { stop -> stop == null || stop == NotDrivable.Resume } }
                        .map { ShareTarget(it.id, SessionRows.ownTitle(it) ?: it.id) }
            } catch (e: ApiError) {
                sessions = emptyList()
                error = e.userMessage
            }
        }
        LaunchedEffect(connection) {
            if (connection == null) return@LaunchedEffect
            // Without the lists the todo goes where the server puts one without a list.
            val me = runCatching { connection.api.getTodosMe() }.getOrNull() ?: return@LaunchedEffect
            lists = me.lists.filter { it.canWrite && !it.archived }.map { ShareTarget(it.id, it.name) }
            if (list == null) list = lists.firstOrNull()?.id
        }

        suspend fun intoSession(
            signedIn: Connection,
            key: String,
        ) {
            val hub = graph.composerHub(signedIn)
            // A draft write replaces the server's text whole: read what is there first, so the shared text goes below
            // it instead of over it.
            hub.sync()
            text?.takeIf { it.isNotBlank() }?.let {
                hub.drafts.appendLines(key, listOf(it.trim()))
                hub.drafts.flush(key)
            }
            hub.attachments.addFiles(key, files.orEmpty())
        }

        ShareScreen(
            state =
                ShareState(
                    text = text,
                    files =
                        files?.map { file ->
                            val picture = file.contentType.startsWith("image/")
                            SharedFile(file.filename, if (picture) PictureBytes(file.bytes) else null)
                        },
                    way = way,
                    sessions = sessions,
                    session = session,
                    lists = lists,
                    list = list,
                    error = error,
                    signedIn = connection != null,
                    working = working,
                ),
            todoTitle = title,
            onWay = { way = it },
            onSession = { session = it },
            onList = { list = it },
            onDo = {
                val signedIn = connection ?: return@ShareScreen
                working = true
                error = null
                scope.launch {
                    try {
                        when (way) {
                            ShareWay.NewSession -> {
                                intoSession(signedIn, NEW_DRAFT_KEY)
                                openOrKeep(graph, signedIn, "pai://createsession")
                            }
                            ShareWay.Session ->
                                session?.let {
                                    intoSession(signedIn, it)
                                    openOrKeep(graph, signedIn, "pai://session/$it")
                                }
                            ShareWay.Todo -> {
                                val words = title.text.toString()
                                graph
                                    .todosStore(signedIn)
                                    .createShared(signedIn.api, words, text, list, files.orEmpty())
                                toast(getString(R.string.compose_share_todo_done, words.trim()))
                                finish()
                            }
                        }
                    } catch (e: ApiError) {
                        // Nothing was made: what was shared and typed is still here to try again.
                        error = e.userMessage
                        working = false
                    }
                }
            },
            onClose = ::finish,
        )
    }

    /** Over the other app, where none of this app's own messages can be drawn. */
    private fun toast(words: String) = Toast.makeText(applicationContext, words, Toast.LENGTH_LONG).show()

    /** While sleep mode puts sessions away, what was shared waits in the message box and the person is told so. */
    private fun openOrKeep(
        graph: AppGraph,
        connection: Connection,
        link: String,
    ) {
        if (graph
                .sleepStore(connection)
                .state.value.asleep
        ) {
            toast(getString(R.string.compose_share_asleep))
            finish()
        } else {
            open(link)
        }
    }

    private fun open(link: String) {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(link), this, MainActivity::class.java)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
        )
        finish()
    }

    private fun sharedText(intent: Intent): String? {
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)
        return listOfNotNull(subject?.takeIf { text?.contains(it) != true }, text).joinToString("\n").ifBlank { null }
    }

    private fun sharedUris(intent: Intent): List<Uri> =
        when (intent.action) {
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        }

    private companion object {
        const val SESSION_LIMIT = 12
    }
}
