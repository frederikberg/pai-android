package com.frederikberg.pai.sessions

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.sessions.SessionActionRules
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.ui.kit.ActionTile
import com.frederikberg.pai.ui.kit.ActionTiles
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.ReportProblemEntry
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** What the sheet says about its session beside the session row itself. */
data class SessionSheetState(
    val session: Session,
    /** The model's name as a person reads it, null while it is not known. */
    val model: String? = null,
    val readAloud: Boolean = false,
    /** Helpers the session runs; no row without one. */
    val helpers: Int = 0,
    val terminal: Boolean = false,
    val now: Instant = Instant.now(),
)

/** What the sheet's presses do. */
class SessionSheetCallbacks(
    val onFind: () -> Unit = {},
    val onPin: () -> Unit = {},
    val onHide: () -> Unit = {},
    val onRename: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onModel: () -> Unit = {},
    val onReadAloud: (Boolean) -> Unit = {},
    val onPicturesAsText: (Boolean) -> Unit = {},
    val onIdle: () -> Unit = {},
    val onCopyLink: () -> Unit = {},
    val onDetails: () -> Unit = {},
    val onHelpers: () -> Unit = {},
    val onTerminal: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onCompact: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/** The choices of "Close when idle": minutes, 0 to keep the session open. */
val IDLE_CHOICES = listOf(0, 60, 120, 480, 1440)

@Composable
fun idleLabel(minutes: Int): String =
    when (minutes) {
        0 -> stringResource(R.string.sessions_idle_never)
        60 -> stringResource(R.string.sessions_idle_hour)
        120 -> stringResource(R.string.sessions_idle_two_hours)
        480 -> stringResource(R.string.sessions_idle_eight_hours)
        1440 -> stringResource(R.string.sessions_idle_day)
        else -> stringResource(R.string.sessions_idle_minutes, minutes)
    }

/** The session's state and when it began: the line under its name. */
@Composable
private fun headLine(state: SessionSheetState): String {
    val context = LocalContext.current
    val doing = dotLabel(SessionRows.dot(state.session))
    val started = momentOf(state.session.createdAt)?.let { PaiTime.inSentence(context, it, state.now) } ?: return doing
    return stringResource(R.string.sessions_sheet_line_short, doing, started)
}

/** Everything that can be done with one session, the same from the list and from inside the conversation. */
@Composable
fun SessionActionsSheet(
    state: SessionSheetState,
    callbacks: SessionSheetCallbacks,
    onDismiss: () -> Unit,
) {
    val session = state.session
    PaiSheet(
        onDismiss,
        Modifier.testTag(SessionsTags.ACTIONS),
        title = sessionName(session),
        subtitle = headLine(state),
    ) {
        val pinned = session.pinnedAt != null
        ActionTiles(
            listOf(
                ActionTile(
                    PaiIcons.search,
                    stringResource(R.string.sessions_find),
                    callbacks.onFind,
                    tag(SessionsTags.ACTION_FIND),
                ),
                ActionTile(
                    if (pinned) PaiIcons.keepFill else PaiIcons.keep,
                    stringResource(if (pinned) R.string.sessions_unpin else R.string.sessions_pin),
                    callbacks.onPin,
                    tag(SessionsTags.ACTION_PIN),
                ),
                ActionTile(
                    PaiIcons.edit,
                    stringResource(R.string.sessions_rename),
                    callbacks.onRename,
                    tag(SessionsTags.ACTION_RENAME),
                ),
                ActionTile(
                    Sign.ExportTranscript.icon,
                    stringResource(R.string.sessions_export),
                    callbacks.onExport,
                    tag(SessionsTags.ACTION_EXPORT),
                ),
            ),
        )
        Spacer(Modifier.height(16.dp))
        Settings(state, callbacks)
        Spacer(Modifier.height(12.dp))
        Ends(session, callbacks)
    }
}

private fun tag(value: String) = Modifier.testTag(value)

/**
 * What belongs to the conversation. The choices about how it runs (its model, when it closes, what was used) unfold
 * under More: they are rarely wanted, and never needed to talk.
 */
@Composable
private fun Settings(
    state: SessionSheetState,
    callbacks: SessionSheetCallbacks,
) {
    var more by rememberSaveable { mutableStateOf(false) }
    PaiGroup(Modifier.padding(horizontal = 16.dp)) {
        PaiSwitchRow(
            stringResource(R.string.sessions_read_aloud),
            state.readAloud,
            callbacks.onReadAloud,
            tag(SessionsTags.ACTION_READ_ALOUD),
            leading = { PaiIcon(Sign.ReadRepliesAloud.icon, null) },
        )
        Entry(R.string.sessions_copy_link, PaiIcons.link, SessionsTags.ACTION_LINK, onClick = callbacks.onCopyLink)
        PaiRow(
            title = stringResource(R.string.sessions_more),
            leading = { PaiIcon(PaiIcons.moreHoriz, null) },
            opens = RowOpens.Here(more),
            modifier = tag(SessionsTags.ACTION_MORE),
            onClick = { more = !more },
        )
        if (more) MoreSettings(state, callbacks)
    }
}

@Composable
private fun MoreSettings(
    state: SessionSheetState,
    callbacks: SessionSheetCallbacks,
) {
    val session = state.session
    Column {
        Entry(
            R.string.sessions_model,
            Sign.Model.icon,
            SessionsTags.ACTION_MODEL,
            value = state.model,
            place = true,
            onClick = callbacks.onModel,
        )
        PaiSwitchRow(
            stringResource(R.string.sessions_pictures_as_text),
            session.imagesAsText,
            callbacks.onPicturesAsText,
            tag(SessionsTags.ACTION_PICTURES_AS_TEXT),
            leading = { PaiIcon(Sign.PicturesAsText.icon, null) },
        )
        val idle = session.idleTimeoutMinutes ?: session.effectiveIdleTimeoutMinutes
        Entry(
            R.string.sessions_idle,
            PaiIcons.timer,
            SessionsTags.ACTION_IDLE,
            value = idle?.let { idleLabel(it) },
            place = true,
            onClick = callbacks.onIdle,
        )
        if (SessionActionRules.canHide(session)) {
            val hidden = session.hiddenAt != null
            Entry(
                if (hidden) R.string.sessions_unhide else R.string.sessions_hide,
                if (hidden) PaiIcons.visibility else PaiIcons.visibilityOff,
                SessionsTags.ACTION_HIDE,
                onClick = callbacks.onHide,
            )
        }
        Entry(
            R.string.sessions_details,
            PaiIcons.info,
            SessionsTags.ACTION_DETAILS,
            place = true,
            onClick = callbacks.onDetails,
        )
        if (state.helpers > 0) {
            PaiRow(
                title = stringResource(R.string.sessions_helpers, state.helpers),
                leading = { PaiIcon(Sign.Subagents.icon, null) },
                opens = RowOpens.Place,
                modifier = tag(SessionsTags.ACTION_HELPERS),
                onClick = callbacks.onHelpers,
            )
        }
        if (state.terminal) {
            Entry(
                R.string.sessions_terminal,
                Sign.Terminal.icon,
                SessionsTags.ACTION_TERMINAL,
                place = true,
                onClick = callbacks.onTerminal,
            )
        }
        if (SessionActionRules.canCompactAndClose(session)) {
            Entry(
                R.string.sessions_summarise_close,
                Sign.SummariseAndClose.icon,
                SessionsTags.ACTION_COMPACT,
                onClick = callbacks.onCompact,
            )
        }
    }
}

/** What ends or restarts the session, and where a problem with it is reported. */
@Composable
private fun Ends(
    session: Session,
    callbacks: SessionSheetCallbacks,
) {
    PaiGroup(Modifier.padding(horizontal = 16.dp)) {
        ReportProblemEntry(sessionId = session.id)
        if (SessionActionRules.canResume(session)) {
            Entry(
                R.string.sessions_resume,
                PaiIcons.playArrow,
                SessionsTags.ACTION_RESUME,
                onClick = callbacks.onResume,
            )
        }
        if (SessionActionRules.canClose(session)) {
            val deletes = SessionActionRules.closeDeletes(session)
            Entry(
                if (deletes) R.string.sessions_close_delete else R.string.sessions_close,
                Sign.CloseSession.icon,
                SessionsTags.ACTION_CLOSE,
                onClick = callbacks.onClose,
            )
        }
        if (SessionActionRules.canDelete(session)) {
            val red = PaiColors.current.red.text
            PaiRow(
                title = stringResource(R.string.sessions_delete),
                titleStyle =
                    com.frederikberg.pai.ui.theme.PaiType.row
                        .copy(color = red),
                leading = { PaiIcon(PaiIcons.delete, null, tint = red) },
                modifier = tag(SessionsTags.ACTION_DELETE),
                onClick = callbacks.onDelete,
            )
        }
    }
}

@Composable
private fun Entry(
    words: Int,
    icon: Int,
    name: String,
    value: String? = null,
    place: Boolean = false,
    onClick: () -> Unit,
) = PaiRow(
    title = stringResource(words),
    leading = { PaiIcon(icon, null) },
    value = value,
    opens = if (place) RowOpens.Place else RowOpens.Nothing,
    modifier = tag(name),
    onClick = onClick,
)

/**
 * One live field with the current name. Saving locks the name; while it is locked, naming can be handed back. A refusal
 * stands under the field with the text still in it.
 */
@Composable
fun SessionRenameSheet(
    session: Session,
    onRename: suspend (title: String, automatic: Boolean) -> String?,
    onDismiss: () -> Unit,
) {
    val state = rememberTextFieldState(SessionRows.ownTitle(session).orEmpty())
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun save(
        automatic: Boolean,
        done: () -> Unit,
    ) {
        if (saving || (!automatic && state.text.isBlank())) return
        saving = true
        scope.launch {
            error = onRename(state.text.toString(), automatic)
            saving = false
            if (error == null) done()
        }
    }
    PaiSheet(
        onDismiss,
        title = stringResource(R.string.sessions_rename_title),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.sessions_rename_save),
                { save(false) { sheet.close() } },
                Modifier.fillMaxWidth().testTag(SessionsTags.RENAME_SAVE),
                enabled = !saving && state.text.isNotBlank(),
            )
        },
    ) { sheet ->
        Column(Modifier.padding(horizontal = 16.dp)) {
            PaiField(
                state = state,
                placeholder = stringResource(R.string.sessions_rename_hint),
                modifier = Modifier.focusWhenShown().testTag(SessionsTags.RENAME_FIELD),
                error = error,
                keyboardOptions =
                    KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                onKeyboardAction = { save(false) { sheet.close() } },
            )
            if (session.titleLocked) {
                PaiButton(
                    stringResource(R.string.sessions_rename_auto),
                    { save(true) { sheet.close() } },
                    Modifier.padding(top = 4.dp).testTag(SessionsTags.RENAME_AUTO),
                    style = PaiButtonStyle.Text,
                    enabled = !saving,
                )
            }
        }
    }
}

/** When the server closes the session for sitting idle. */
@Composable
fun SessionIdleSheet(
    current: Int?,
    onChoose: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(onDismiss, title = stringResource(R.string.sessions_idle)) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            IDLE_CHOICES.forEach { minutes ->
                PaiRow(
                    title = idleLabel(minutes),
                    trailing = { PaiRadio(minutes == current) },
                    onClick = { sheet.close { onChoose(minutes) } },
                )
            }
        }
    }
}

/** The whole conversation, or what was said from a chosen day and time on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionExportSheet(
    onExport: (since: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    PaiSheet(onDismiss, title = stringResource(R.string.sessions_export_title)) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            PaiRow(
                title = stringResource(R.string.sessions_export_all),
                leading = { PaiIcon(PaiIcons.iosShare, null) },
                onClick = { sheet.close { onExport(null) } },
            )
            PaiRow(
                title = stringResource(R.string.sessions_export_from),
                leading = { PaiIcon(PaiIcons.schedule, null) },
                onClick = { picking = true },
            )
        }
    }
    if (picking && pickedDay == null) {
        val state = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                PaiButton(
                    stringResource(R.string.sessions_export_next),
                    { pickedDay = state.selectedDateMillis },
                    style = PaiButtonStyle.Text,
                    enabled = state.selectedDateMillis != null,
                )
            },
            dismissButton = {
                PaiButton(stringResource(R.string.sessions_cancel), { picking = false }, style = PaiButtonStyle.Text)
            },
        ) { DatePicker(state) }
    }
    pickedDay?.let { day ->
        val context = LocalContext.current
        val state = rememberTimePickerState(is24Hour = DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { pickedDay = null },
            title = { androidx.compose.material3.Text(stringResource(R.string.sessions_export_time)) },
            text = { TimePicker(state) },
            confirmButton = {
                PaiButton(
                    stringResource(R.string.sessions_ok),
                    {
                        // The picker answers in milliseconds at midnight UTC of the day; the time is the phone's.
                        val date = Instant.ofEpochMilli(day).atZone(ZoneOffset.UTC).toLocalDate()
                        val from = date.atTime(LocalTime.of(state.hour, state.minute)).atZone(ZoneId.systemDefault())
                        pickedDay = null
                        picking = false
                        onExport(from.toInstant().toString())
                        onDismiss()
                    },
                    style = PaiButtonStyle.Text,
                )
            },
            dismissButton = {
                PaiButton(stringResource(R.string.sessions_cancel), { pickedDay = null }, style = PaiButtonStyle.Text)
            },
        )
    }
}
