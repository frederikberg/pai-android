package com.frederikberg.pai.feedback

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.feedback.Report
import com.frederikberg.pai.kit.feedback.ReportFile
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PaiTone
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType

object ReportTags {
    const val FIELD = "report-field"
    const val SEND = "report-send"
    const val ADD_PICTURE = "report-add-picture"
    const val TAKE_PHOTO = "report-take-photo"
}

/** What the report page draws. */
data class ReportView(
    val draft: Report,
    val sessionName: String?,
    val sentAlong: String,
    val pictures: Map<String, ImageBitmap> = emptyMap(),
    val sending: Boolean = false,
    val restored: Boolean = true,
)

/** The page a report is written on. [dictation] is the recording that stands in the field's footer while it runs. */
@Composable
fun ReportScreen(
    state: ReportView,
    field: TextFieldState,
    dictation: (@Composable (Modifier) -> Unit)?,
    onDictate: () -> Unit,
    onClose: () -> Unit,
    onSend: () -> Unit,
    onDiscard: () -> Unit,
    onAddPicture: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemove: (String) -> Unit,
    onInclude: (Boolean) -> Unit,
    onSpace: (String) -> Unit,
) {
    val draft = state.draft
    val colors = PaiColors.current
    PaiScaffold(
        topBar = {
            PushedBar(stringResource(R.string.feedback_title), onClose, close = true) {
                PaiButton(
                    stringResource(if (state.sending) R.string.feedback_sending else R.string.feedback_send),
                    onSend,
                    Modifier.testTag(ReportTags.SEND),
                    enabled =
                        state.restored &&
                            !state.sending &&
                            dictation == null &&
                            (field.text.isNotBlank() || draft.isWorthKeeping),
                )
                MoreButton {
                    Item(
                        stringResource(R.string.feedback_discard),
                        PaiIcons.delete,
                        danger = true,
                    ) { onDiscard() }
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            val sides = Modifier.padding(horizontal = 16.dp)
            draft.refusal?.let {
                NoticeCard(
                    it,
                    sides.padding(bottom = 12.dp),
                    title = stringResource(R.string.feedback_not_sent_title),
                    hue = PaiHue.Red,
                )
            }
            Text(
                stringResource(R.string.feedback_lead),
                style = PaiType.body,
                color = colors.on2,
                modifier = sides.padding(top = 4.dp, bottom = 16.dp),
            )
            if (!state.restored) return@Column
            PaiField(
                state = field,
                placeholder = stringResource(R.string.feedback_placeholder),
                modifier = sides.testTag(ReportTags.FIELD),
                singleLine = false,
                minHeight = 190.dp,
                enabled = !state.sending,
                footer = {
                    if (dictation != null) {
                        dictation(Modifier.fillMaxWidth())
                    } else {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (field.text.isEmpty()) "" else stringResource(R.string.feedback_draft),
                                style = PaiType.meta,
                                color = colors.on3,
                                modifier = Modifier.weight(1f),
                            )
                            PaiChip(stringResource(R.string.feedback_dictate), icon = PaiIcons.mic, onClick = onDictate)
                        }
                    }
                },
            )
            Pictures(state, onAddPicture, onTakePhoto, onRemove)
            Spacer(Modifier.height(16.dp))
            PaiGroup(sides) {
                if (draft.sessionId != null) {
                    PaiSwitchRow(
                        stringResource(R.string.feedback_include_session),
                        draft.includeSession,
                        onInclude,
                        leading = { PaiIcon(Sign.Session.icon, null) },
                        second = state.sessionName ?: stringResource(R.string.feedback_session_unnamed),
                    )
                }
                PaiRow(
                    title = stringResource(R.string.feedback_sent_along),
                    leading = { PaiIcon(PaiIcons.smartphone, null) },
                    second = state.sentAlong,
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    SpaceChooser(draft, onSpace)
}

@Composable
private fun Pictures(
    state: ReportView,
    onAddPicture: () -> Unit,
    onTakePhoto: () -> Unit,
    onRemove: (String) -> Unit,
) {
    val files = state.draft.files
    val full = files.size >= Report.MOST_FILES
    SectionLabel(stringResource(R.string.feedback_pictures))
    val buttons: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (full) {
                Text(
                    stringResource(R.string.feedback_full, Report.MOST_FILES),
                    style = PaiType.body2,
                    color = PaiColors.current.on2,
                )
            }
            Choice(R.string.feedback_add_picture, PaiIcons.photoLibrary, !full, ReportTags.ADD_PICTURE, onAddPicture)
            Choice(R.string.feedback_take_photo, PaiIcons.photoCamera, !full, ReportTags.TAKE_PHOTO, onTakePhoto)
        }
    }
    val sides = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    if (files.size == 1 && !isLargeText()) {
        Row(sides, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Thumbnail(files[0], 1, state.pictures[files[0].id], onRemove)
            buttons(Modifier.weight(1f))
        }
    } else {
        if (files.isNotEmpty()) {
            Row(
                sides.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                files.forEachIndexed { index, file ->
                    Thumbnail(file, index + 1, state.pictures[file.id], onRemove)
                }
            }
        }
        buttons(sides)
    }
}

@Composable
private fun Choice(
    text: Int,
    icon: Int,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    PaiCard(Modifier.testTag(tag), tone = PaiTone.Field, shape = PaiShapes.field) {
        PaiRow(
            title = stringResource(text),
            leading = { PaiIcon(icon, null) },
            onClick = onClick.takeIf { enabled },
            padding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        )
    }
}

@Composable
private fun Thumbnail(
    file: ReportFile,
    number: Int,
    picture: ImageBitmap?,
    onRemove: (String) -> Unit,
) {
    val colors = PaiColors.current
    val name =
        if (file.isScreen) {
            stringResource(R.string.feedback_screen_before)
        } else {
            stringResource(R.string.feedback_picture, number)
        }
    Box(Modifier.size(width = 96.dp, height = 148.dp).clip(PaiShapes.field).background(colors.card)) {
        if (picture != null) {
            Image(picture, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (file.isScreen) {
            Text(
                name,
                style = PaiType.meta,
                color = colors.on,
                textAlign = TextAlign.Center,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(colors.field)
                        .padding(4.dp),
            )
        }
        RemoveMark(
            stringResource(R.string.feedback_remove_picture, name),
            { onRemove(file.id) },
            Modifier.align(Alignment.TopEnd),
        )
    }
}

/** A small dark dot with an X in the corner of a picture, on a square large enough to press. */
@Composable
private fun RemoveMark(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(40.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).background(PaiColors.current.on, CircleShape), contentAlignment = Alignment.Center) {
            PaiIcon(PaiIcons.close, null, tint = PaiColors.current.bg, size = 16.dp)
        }
    }
}

/** Asked when the server cannot tell which of a guest's spaces a report belongs to. */
@Composable
private fun SpaceChooser(
    draft: Report,
    onSpace: (String) -> Unit,
) {
    var dismissed by rememberSaveable(draft.id, draft.spaces.size) { mutableStateOf(false) }
    if (draft.spaces.isEmpty() || dismissed) return
    PaiSheet(
        onDismiss = { dismissed = true },
        title = stringResource(R.string.feedback_space_title),
        subtitle = stringResource(R.string.feedback_space_text),
    ) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            draft.spaces.forEach { space ->
                PaiRow(
                    title = space.name.ifBlank { space.namespace },
                    second = if (space.shared) stringResource(R.string.feedback_space_shared) else null,
                    trailing = { PaiRadio(space.namespace == draft.namespace) },
                    onClick = { sheet.close { onSpace(space.namespace) } },
                )
            }
        }
    }
}
