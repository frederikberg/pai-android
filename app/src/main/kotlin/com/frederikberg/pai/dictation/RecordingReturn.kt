package com.frederikberg.pai.dictation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.dictation.DictationPhase
import com.frederikberg.pai.kit.dictation.DictationState
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.ui.kit.LocalNoticeBoard
import com.frederikberg.pai.ui.kit.NoticeBoard
import com.frederikberg.pai.ui.kit.StateDot
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

object RecordingReturnTags {
    const val STRIP = "recording-return-strip"
}

/**
 * Whether a take that writes into [key] is out of sight: it is a session's message box (or the new-session one) and
 * the screen in front is not that one. [front] is the session or new-session screen in front, null on any other.
 */
internal fun isElsewhere(
    state: DictationState,
    front: Route?,
): Boolean {
    val key = state.draftKey?.takeIf { state.isActive && isSessionTarget(it) } ?: return false
    return if (key == NEW_DRAFT_KEY) front !is Route.NewSession else (front as? Route.Session)?.id != key
}

/**
 * While a take runs into a message box the person has left, every screen carries a strip under its bar that names
 * where the words go; a press goes back to it. It stands still: no meter, no timer.
 */
@Composable
fun RecordingReturnHost(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    front: Route?,
) {
    val dictation = remember(graph, connection) { graph.dictation(connection) }
    val state by dictation.state.collectAsState()
    val key = state.draftKey
    val away = isElsewhere(state, front)
    val title = stringResource(dictationTitle(state))
    val calm = state.phase == DictationPhase.Recording && !state.muted
    val board = LocalNoticeBoard.current
    DisposableEffect(board, key, away, title, calm) {
        val strip: (@Composable () -> Unit)? =
            if (!away || key == null) {
                null
            } else {
                {
                    val sessions = remember(graph, connection) { graph.sessionDirectory(connection) }
                    val named: Flow<Session?> =
                        remember(key) {
                            if (key ==
                                NEW_DRAFT_KEY
                            ) {
                                flowOf(null)
                            } else {
                                sessions.session(key)
                            }
                        }
                    val session by named.collectAsState(null)
                    val context = LocalContext.current
                    val place = dictationPlace(context, key) { session?.title?.takeIf { it.isNotBlank() } }
                    place?.let {
                        RecordingReturnStrip(
                            title,
                            it,
                            calm,
                            onOpen = {
                                if (key ==
                                    NEW_DRAFT_KEY
                                ) {
                                    nav.returnToNewSession()
                                } else {
                                    nav.returnToSession(key)
                                }
                            },
                        )
                    }
                }
            }
        board?.setStrip(NoticeBoard.RECORDING_SLOT, strip)
        onDispose { board?.setStrip(NoticeBoard.RECORDING_SLOT, null) }
    }
}

/** "Dictating · Into <session>": red while the microphone listens, amber while it is muted, connecting or finishing. */
@Composable
fun RecordingReturnStrip(
    title: String,
    place: String,
    listening: Boolean,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hue = if (listening) PaiColors.current.red else PaiColors.current.amber
    val words = stringResource(R.string.sessiontools_return_strip, title, place)
    val spoken = stringResource(R.string.sessiontools_return_strip_cd, title, place)
    Row(
        modifier
            .fillMaxWidth()
            .background(hue.container)
            .clickable(onClick = onOpen)
            .semantics { role = Role.Button }
            .clearAndSetSemantics { contentDescription = spoken }
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag(RecordingReturnTags.STRIP),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        StateDot(hue.solid)
        Text(words, style = PaiType.row, color = hue.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
