package com.frederikberg.pai.composer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.attachments.PictureTextBlock
import com.frederikberg.pai.contract.DraftAttachment
import com.frederikberg.pai.contract.ReadAs
import com.frederikberg.pai.kit.api.DraftAttachmentText
import com.frederikberg.pai.kit.drafts.PictureReading
import com.frederikberg.pai.kit.drafts.ReadingMark

object PictureTextSheetTags {
    const val SHEET = "picture-text-sheet"
    const val SWITCH = "picture-text-switch"
}

/**
 * How one composer picture goes to the model: the picture itself, or the text OCR reads from it. The switch acts at
 * once; the text that will be sent shows once the reading is in. [row] is the picture's row on the server as it stands.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PictureTextSheet(
    name: String,
    row: DraftAttachment,
    textOf: suspend () -> DraftAttachmentText?,
    onSwitch: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val asText = row.readAs == ReadAs.Text.raw
    val mark = PictureReading.markOf(row)
    val ready = mark == ReadingMark.Text
    var text by remember { mutableStateOf<String?>(null) }
    // Changes when the text on the server may have, so a reading that finishes is fetched once.
    LaunchedEffect(ready, row.textChars) { text = if (ready) textOf()?.text else null }
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.testTag(PictureTextSheetTags.SHEET)) {
        Column(
            Modifier.navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.compose_as_text_switch),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = asText,
                    onCheckedChange = onSwitch,
                    modifier = Modifier.testTag(PictureTextSheetTags.SWITCH),
                )
            }
            Text(
                stringResource(
                    when {
                        !asText -> R.string.compose_as_text_off
                        mark == ReadingMark.NoText -> R.string.compose_chip_no_text_problem
                        mark == ReadingMark.NotRead -> R.string.compose_chip_not_read_problem
                        else -> R.string.compose_as_text_on
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (mark == ReadingMark.Reading) {
                Text(stringResource(R.string.compose_as_text_reading), style = MaterialTheme.typography.bodySmall)
            }
            text?.let { PictureTextBlock(it) }
        }
    }
}
