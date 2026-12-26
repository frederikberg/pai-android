package com.frederikberg.pai.dictation

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

/**
 * A recording in place of the field it writes into: it starts when it is shown, asks for the microphone when it has
 * to, and shows the time, the level, Cancel and Done.
 *
 * [target] names what the words are for, one per field; there is one microphone, so a second bar ends the first.
 * [onWords] gets all words of this take so far each time they change; the field shows them and puts them where its
 * cursor was. [onEnd] is called once with whether they are kept: true after Done, false after Cancel or when nothing
 * could be recorded, and the bar goes.
 */
@Composable
fun RecordingBar(
    graph: AppGraph,
    connection: Connection,
    target: String,
    onWords: (String) -> Unit,
    onEnd: (kept: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.not_available_yet),
            style = PaiType.body2,
            color = PaiColors.current.on2,
            modifier = Modifier.weight(1f),
        )
        PaiButton(
            stringResource(R.string.sessiontools_recording_cancel),
            { onEnd(false) },
            style = PaiButtonStyle.Text,
        )
    }
}
