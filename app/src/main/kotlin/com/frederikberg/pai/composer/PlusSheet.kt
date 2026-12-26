package com.frederikberg.pai.composer

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors

/** What the plus sheet offers here; what is null does not exist for this message box. */
data class PlusView(
    val clipboardHasPicture: Boolean = false,
    val recordings: Int = 0,
    val readAloud: Boolean? = null,
    /** A message waits for the running turn to end. */
    val canSendNow: Boolean = false,
    val canUndoSend: Boolean = false,
    val canMoveToBackground: Boolean = false,
) {
    val hasSession get() =
        readAloud != null || canSendNow || canUndoSend || canMoveToBackground
}

/** What a row of the plus sheet does once the sheet is gone. */
enum class PlusAction {
    Photo,
    Camera,
    File,
    PastePicture,
    PastMessages,
    PastRecordings,
    Note,
    SendNow,
    UndoSend,
    Background,
}

@Composable
fun PlusSheet(
    view: PlusView,
    onAction: (PlusAction) -> Unit,
    onReadAloud: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) = PaiSheet(onDismiss) { sheet ->
    val pick = { action: PlusAction -> sheet.close { onAction(action) } }
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        SectionLabel(stringResource(R.string.compose_plus_add), inset = 4.dp)
        PaiGroup {
            PlusRow(Sign.AddPhoto.icon, R.string.compose_action_photo) { pick(PlusAction.Photo) }
            PlusRow(Sign.TakePhoto.icon, R.string.compose_action_camera) { pick(PlusAction.Camera) }
            PlusRow(Sign.AddFile.icon, R.string.compose_action_file) { pick(PlusAction.File) }
            if (view.clipboardHasPicture) {
                PlusRow(PaiIcons.contentPaste, R.string.compose_action_paste) { pick(PlusAction.PastePicture) }
            }
        }
        SectionLabel(stringResource(R.string.compose_plus_bring_back), inset = 4.dp)
        PaiGroup {
            PlusRow(Sign.PastMessages.icon, R.string.compose_past_messages_title, RowOpens.Place) {
                pick(PlusAction.PastMessages)
            }
            PlusRow(
                Sign.PastRecordings.icon,
                R.string.sessiontools_past_recordings_title,
                RowOpens.Place,
                value = view.recordings.takeIf { it > 0 }?.toString(),
            ) { pick(PlusAction.PastRecordings) }
            PlusRow(Sign.TemporaryNote.icon, R.string.compose_note_title, RowOpens.Place) { pick(PlusAction.Note) }
        }
        if (view.hasSession) {
            SectionLabel(stringResource(R.string.compose_plus_session), inset = 4.dp)
            PaiGroup {
                view.readAloud?.let {
                    PaiSwitchRow(
                        stringResource(R.string.compose_plus_read_aloud),
                        it,
                        onReadAloud,
                        Modifier.testTag(ComposerTags.PLAYBACK),
                        leading = { Leading(Sign.ReadRepliesAloud.icon) },
                    )
                }
                if (view.canSendNow) {
                    PlusRow(Sign.SendNow.icon, R.string.compose_action_send_now) { pick(PlusAction.SendNow) }
                }
                if (view.canUndoSend) {
                    PlusRow(Sign.UndoSend.icon, R.string.compose_action_undo_send) { pick(PlusAction.UndoSend) }
                }
                if (view.canMoveToBackground) {
                    PlusRow(
                        Sign.MoveToBackground.icon,
                        R.string.compose_action_background,
                    ) { pick(PlusAction.Background) }
                }
            }
        }
    }
}

@Composable
private fun PlusRow(
    icon: Int,
    title: Int,
    opens: RowOpens = RowOpens.Nothing,
    value: String? = null,
    onClick: () -> Unit,
) = PaiRow(stringResource(title), leading = { Leading(icon) }, value = value, opens = opens, onClick = onClick)

@Composable
private fun Leading(icon: Int) = PaiIcon(icon, null, tint = PaiColors.current.on2)
