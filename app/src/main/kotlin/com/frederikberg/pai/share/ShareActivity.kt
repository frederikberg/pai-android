package com.frederikberg.pai.share

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.composer.PickedFiles
import com.frederikberg.pai.composer.composerHub
import com.frederikberg.pai.kit.api.listSessions
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.session.SessionState
import com.frederikberg.pai.ui.theme.PaiTheme
import kotlinx.coroutines.launch

/**
 * Receives what another app shares into PAI: text goes below what the picked session's draft holds,
 * files go onto that draft as attachments, and the session opens with them in its composer.
 */
class ShareActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val graph = (application as PaiApp).currentGraph()
        val text = sharedText(intent)
        val uris = sharedUris(intent)
        setContent {
            PaiTheme {
                val session by graph.session.state.collectAsState()
                val connection = (session as? SessionState.SignedIn)?.connection
                var state by remember {
                    mutableStateOf(ShareState(text, uris.size, sessions = null, signedIn = connection != null))
                }
                val scope = rememberCoroutineScope()
                LaunchedEffect(connection) {
                    if (connection == null) return@LaunchedEffect
                    state =
                        try {
                            val page = connection.api.listSessions(limit = SESSION_LIMIT)
                            val targets =
                                page.sessions.map { ShareTarget(it.id, it.title ?: it.initialMessage ?: it.id) }
                            state.copy(sessions = targets)
                        } catch (e: ApiError) {
                            state.copy(sessions = emptyList(), error = e.userMessage)
                        }
                }
                ShareScreen(
                    state = state,
                    onPick = { target ->
                        val signedIn = connection ?: return@ShareScreen
                        state = state.copy(staging = true)
                        scope.launch {
                            val hub = graph.composerHub(signedIn)
                            val key = target?.id ?: NEW_DRAFT_KEY
                            // Everything that waits comes first, so an activity torn down meanwhile (a rotation)
                            // leaves the draft untouched rather than holding the text without the files.
                            val files = PickedFiles.read(this@ShareActivity, uris)
                            // A draft write replaces the server's text whole: read what is there first, so the
                            // shared text goes below it instead of over it.
                            hub.sync()
                            text?.takeIf { it.isNotBlank() }?.let {
                                hub.drafts.appendLines(key, listOf(it.trim()))
                                hub.drafts.flush(key)
                            }
                            hub.attachments.addFiles(key, files)
                            open(if (target == null) "pai://createsession" else "pai://session/${target.id}")
                        }
                    },
                    onClose = ::finish,
                )
            }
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
        const val SESSION_LIMIT = 50
    }
}
