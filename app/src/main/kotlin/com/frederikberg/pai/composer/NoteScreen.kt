package com.frederikberg.pai.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.drafts.NEW_DRAFT_KEY
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.withContext

const val NOTE_FIELD_TAG = "temporary-note-field"

/** The one temporary note: it saves itself with every change and is there again next time. */
@Composable
fun NoteRoute(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    sessionId: String?,
) {
    val hub = graph.composerHub(connection)
    val field = rememberTextFieldState(hub.note.text)
    LaunchedEffect(field) {
        snapshotFlow { field.text.toString() }.drop(1).collect { withContext(Dispatchers.IO) { hub.note.write(it) } }
    }
    NoteScreen(
        field = field,
        onBack = nav::back,
        onAttach = {
            hub.note.write(field.text.toString())
            val file = hub.note.asFile(graph.appContext.getString(R.string.compose_note_file))
            hub.attachments.addFiles(sessionId ?: NEW_DRAFT_KEY, listOf(file))
            graph.notices.show(graph.appContext.getString(R.string.compose_note_attached))
            nav.back()
        },
        onClear = {
            val kept = field.text.toString()
            field.setTextAndPlaceCursorAtEnd("")
            graph.notices.show(
                graph.appContext.getString(R.string.compose_note_cleared),
                graph.appContext.getString(R.string.compose_undo),
            ) {
                // The page may be gone by now, so the note itself takes the text back too.
                hub.note.write(kept)
                field.setTextAndPlaceCursorAtEnd(kept)
            }
        },
    )
}

@Composable
fun NoteScreen(
    field: TextFieldState,
    onBack: () -> Unit,
    onAttach: () -> Unit,
    onClear: () -> Unit,
) {
    // In large text the button beside the title would break it in the middle of a word, so it goes under the note.
    val large = isLargeText()
    val attach: @Composable (Modifier) -> Unit = { modifier ->
        PaiButton(
            stringResource(R.string.compose_note_attach),
            onAttach,
            modifier,
            style = PaiButtonStyle.Tonal,
            enabled = field.text.isNotBlank(),
        )
    }
    PaiScaffold(
        topBar = {
            PushedBar(stringResource(R.string.compose_note_title), onBack) {
                if (field.text.isNotEmpty()) {
                    PaiIconButton(PaiIcons.delete, stringResource(R.string.compose_note_clear), onClear)
                }
                if (!large) attach(Modifier.padding(end = 8.dp))
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.compose_note_kept), style = PaiType.body2, color = PaiColors.current.on2)
            // The field takes the modifier for its text alone, so the height is shared out around it.
            Box(Modifier.weight(1f)) {
                PaiField(
                    field,
                    stringResource(R.string.compose_note_placeholder),
                    Modifier
                        .fillMaxSize()
                        .focusWhenShown()
                        .testTag(NOTE_FIELD_TAG),
                    singleLine = false,
                )
            }
            if (large) attach(Modifier.fillMaxWidth().padding(bottom = 12.dp))
        }
    }
}
