package com.frederikberg.pai.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.SentMessages
import com.frederikberg.pai.kit.dictation.RecordingLibrary
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Sign

object HistoryTags {
    const val RECORDINGS = "history-recordings"
    const val MESSAGES = "history-messages"
}

/** What was dictated and sent from this phone, each in its own list. */
@Composable
fun HistoryPage(
    recordings: Int,
    messages: Int,
    onRecordings: () -> Unit,
    onMessages: () -> Unit,
) {
    PageSection(
        null,
        stringResource(R.string.settings_history_intro, RecordingLibrary.KEEP, SentMessages.KEEP),
    ) {
        PaiRow(
            title = stringResource(R.string.settings_history_recordings),
            modifier = Modifier.testTag(HistoryTags.RECORDINGS),
            leading = { PaiIcon(Sign.PastRecordings.icon, null) },
            value = recordings.toString(),
            opens = RowOpens.Place,
            onClick = onRecordings,
        )
        PaiRow(
            title = stringResource(R.string.settings_history_messages),
            modifier = Modifier.testTag(HistoryTags.MESSAGES),
            leading = { PaiIcon(Sign.PastMessages.icon, null) },
            value = messages.toString(),
            opens = RowOpens.Place,
            onClick = onMessages,
        )
    }
}
