package com.frederikberg.pai.feedback

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.feedback.CrashRecord
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch

/** Sends the note of a crash as a report of its own. */
internal fun AppGraph.sendCrash(
    context: android.content.Context,
    connection: Connection,
    record: CrashRecord,
) {
    val words = context.getString(R.string.feedback_crash_words)
    val store = reportStore(connection)
    appScope.launch { announce(context, store.sendNote(words, "crash.txt", record.text(), sentAlong())) }
}

/** Offers to send the note of the last crash, once, over whatever is on screen. */
@Composable
fun CrashSheetHost(
    graph: AppGraph,
    connection: Connection,
) {
    val context = LocalContext.current
    val file = remember(context) { CrashRecorder.file(context.applicationContext) }
    var record by remember { mutableStateOf(file.read()?.takeIf { !it.offered }) }
    val noted = record ?: return
    val answered = {
        file.markOffered()
        record = null
    }
    CrashSheet(
        text = noted.text(),
        onSend = {
            answered()
            graph.sendCrash(context, connection, noted)
        },
        onDismiss = answered,
    )
}

@Composable
fun CrashSheet(
    text: String,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    var shown by rememberSaveable { mutableStateOf(false) }
    PaiSheet(onDismiss = onDismiss, title = stringResource(R.string.feedback_crash_title)) { sheet ->
        val colors = PaiColors.current
        Text(
            stringResource(R.string.feedback_crash_text),
            style = PaiType.body,
            color = colors.on2,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            PaiButton(
                stringResource(R.string.feedback_crash_send),
                { sheet.close(onSend) },
                Modifier.fillMaxWidth(),
            )
            PaiButton(
                stringResource(R.string.feedback_crash_later),
                { sheet.close() },
                Modifier.fillMaxWidth(),
                style = PaiButtonStyle.Text,
            )
        }
        PaiRow(
            title = stringResource(R.string.feedback_crash_show),
            opens = RowOpens.Here(shown),
            onClick = { shown = !shown },
        )
        if (shown) {
            PaiCard(Modifier.padding(horizontal = 16.dp).clip(PaiShapes.field).background(colors.field)) {
                SelectionContainer {
                    Text(text, style = PaiType.mono, color = colors.on, modifier = Modifier.padding(12.dp))
                }
            }
        }
    }
}
