package com.frederikberg.pai.composer

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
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
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

object PictureTextSheetTags {
    const val SHEET = "picture-text-sheet"
    const val SWITCH = "picture-text-switch"
}

/**
 * One picture of the message, large, and how it goes to the model: the picture itself, or the text read from it. The
 * switch acts at once; the text that will be sent shows once the reading is in. [row] is the picture's row on the
 * server as it stands, null while there is none.
 */
@Composable
fun PictureTextSheet(
    name: String,
    picture: PictureBytes?,
    row: DraftAttachment?,
    textOf: suspend () -> DraftAttachmentText?,
    onSwitch: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) = PaiSheet(onDismiss, Modifier.testTag(PictureTextSheetTags.SHEET), title = name) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rememberPicture(picture, PREVIEW_EDGE)?.let {
            Image(
                it,
                name,
                Modifier.fillMaxWidth().heightIn(max = 440.dp).clip(PaiShapes.field),
                contentScale = ContentScale.Fit,
            )
        }
        if (row != null && PictureReading.canSwitch(row)) AsText(row, textOf, onSwitch)
    }
}

@Composable
private fun AsText(
    row: DraftAttachment,
    textOf: suspend () -> DraftAttachmentText?,
    onSwitch: (Boolean) -> Unit,
) {
    val asText = row.readAs == ReadAs.Text.raw
    val mark = PictureReading.markOf(row)
    val ready = mark == ReadingMark.Text
    var text by remember { mutableStateOf<String?>(null) }
    // Changes when the text on the server may have, so a reading that finishes is fetched once.
    LaunchedEffect(ready, row.textChars) { text = if (ready) textOf()?.text else null }
    PaiGroup {
        PaiSwitchRow(
            stringResource(R.string.compose_as_text_switch),
            asText,
            onSwitch,
            Modifier.testTag(PictureTextSheetTags.SWITCH),
        )
    }
    Text(
        stringResource(
            when {
                !asText -> R.string.compose_as_text_off
                mark == ReadingMark.NoText -> R.string.compose_chip_no_text_problem
                mark == ReadingMark.NotRead -> R.string.compose_chip_not_read_problem
                mark == ReadingMark.Reading -> R.string.compose_as_text_reading
                else -> R.string.compose_as_text_on
            },
        ),
        style = PaiType.body2,
        color = PaiColors.current.on2,
    )
    text?.let { PictureTextBlock(it) }
}

private const val PREVIEW_EDGE = 1600
