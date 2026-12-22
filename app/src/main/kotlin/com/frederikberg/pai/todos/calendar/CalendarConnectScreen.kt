package com.frederikberg.pai.todos.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.kit.todos.ConnectForm
import com.frederikberg.pai.kit.todos.ConnectStep

/** What a press in the connect flow does. */
class ConnectActions(
    val onEdit: ((ConnectForm) -> ConnectForm) -> Unit,
    val onSignIn: (String) -> Unit,
    val onReloadCalendars: () -> Unit,
    val onChooseCalendar: () -> Unit,
    val onChooseScope: () -> Unit,
    val onRefreshPreview: () -> Unit,
    val onStart: () -> Unit,
    val onBack: () -> Unit,
    val onLeave: () -> Unit,
)

/**
 * The four steps of connecting a calendar. The password lives here, in this screen's memory only (never saved
 * with the instance state), and is dropped the moment the server accepted it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarConnectScreen(
    form: ConnectForm,
    lists: List<TodoList>,
    suggestedHosts: List<String>,
    actions: ConnectActions,
) {
    var password by remember { mutableStateOf("") }
    LaunchedEffect(form.account) { if (form.account != null) password = "" }
    val atFirst = form.step == ConnectStep.Account
    BackHandler { if (atFirst) actions.onLeave() else actions.onBack() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(stringResource(R.string.todos_cal_connect_title))
                        Text(
                            stringResource(R.string.todos_cal_step, form.step.ordinal + 1),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (atFirst) actions.onLeave() else actions.onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (form.step) {
                ConnectStep.Account ->
                    AccountStep(form, suggestedHosts, password, { password = it }, actions)
                ConnectStep.Calendar -> CalendarStep(form, actions)
                ConnectStep.Scope -> ScopeStep(form, lists, actions)
                ConnectStep.Review -> ReviewStep(form, actions)
            }
            form.failure?.let {
                Text(
                    failureWords(it),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(CalendarTags.ERROR),
                )
            }
        }
    }
}

@Composable
private fun AccountStep(
    form: ConnectForm,
    suggestedHosts: List<String>,
    password: String,
    onPassword: (String) -> Unit,
    actions: ConnectActions,
) {
    val ready = form.url.isNotBlank() && form.username.isNotBlank() && password.isNotEmpty() && !form.busy
    OutlinedTextField(
        form.url,
        { v -> actions.onEdit { it.copy(url = v) } },
        label = { Text(stringResource(R.string.todos_cal_address)) },
        placeholder = { Text(stringResource(R.string.todos_cal_address_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.ADDRESS),
    )
    if (suggestedHosts.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            suggestedHosts.take(SUGGESTIONS_SHOWN).forEach { host ->
                OutlinedButton(onClick = { actions.onEdit { it.copy(url = host) } }) { Text(host) }
            }
        }
    }
    OutlinedTextField(
        form.username,
        { v -> actions.onEdit { it.copy(username = v) } },
        label = { Text(stringResource(R.string.todos_cal_user)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.USER),
    )
    PasswordField(password, onPassword, ready) { actions.onSignIn(password) }
    Text(
        stringResource(R.string.todos_cal_password_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(
        onClick = { actions.onSignIn(password) },
        enabled = ready,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.SIGN_IN),
    ) { Text(stringResource(if (form.busy) R.string.todos_cal_signing_in else R.string.todos_cal_sign_in)) }
}

/** A password field that is write-only: masked, no suggestions, never read back from anywhere. */
@Composable
internal fun PasswordField(
    value: String,
    onValue: (String) -> Unit,
    canSubmit: Boolean,
    tag: String = CalendarTags.PASSWORD,
    onSubmit: () -> Unit,
) {
    OutlinedTextField(
        value,
        onValue,
        label = { Text(stringResource(R.string.todos_cal_password)) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions =
            KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
            ),
        keyboardActions = KeyboardActions(onDone = { if (canSubmit) onSubmit() }),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

@Composable
private fun CalendarStep(
    form: ConnectForm,
    actions: ConnectActions,
) {
    Text(stringResource(R.string.todos_cal_which), style = MaterialTheme.typography.titleMedium)
    form.account?.let {
        if (it.hosts.isNotEmpty()) {
            Text(
                stringResource(R.string.todos_cal_hosts, it.hosts.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    val newChosen = form.chosen == null
    Choice(newChosen, onClick = { actions.onEdit { it.copy(chosen = null) } }, tag = CalendarTags.calendar("new")) {
        Text(stringResource(R.string.todos_cal_new_calendar))
    }
    if (newChosen) {
        OutlinedTextField(
            form.newName,
            { v -> actions.onEdit { it.copy(newName = v) } },
            label = { Text(stringResource(R.string.todos_cal_new_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
        )
        Text(
            stringResource(R.string.todos_cal_new_note),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 40.dp),
        )
    }
    form.calendars.forEach { calendar ->
        val why = unusable(calendar)
        Choice(
            form.chosen == calendar.url,
            onClick = { actions.onEdit { it.copy(chosen = calendar.url) } },
            enabled = why == null,
            tag = CalendarTags.calendar(calendar.url),
        ) {
            Column {
                Text(calendar.name)
                calendar.items?.let {
                    Text(
                        pluralStringResource(R.plurals.todos_cal_items, it, it),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                why?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (calendar.sharedWith > 0) {
                    Text(
                        pluralStringResource(R.plurals.todos_cal_shared, calendar.sharedWith, calendar.sharedWith),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (form.chosen == calendar.url && (calendar.items ?: 0) > 0) {
                    Text(stringResource(R.string.todos_cal_nonempty), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (form.calendars.isEmpty() && form.failure != null) {
        TextButton(onClick = actions.onReloadCalendars) { Text(stringResource(R.string.todos_retry)) }
    }
    val canContinue =
        !form.busy &&
            (if (newChosen) form.newName.isNotBlank() else form.chosenCalendar?.let { unusable(it) == null } == true)
    Button(
        onClick = actions.onChooseCalendar,
        enabled = canContinue,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.CONTINUE),
    ) { Text(stringResource(R.string.todos_cal_continue)) }
}

/** Why a calendar cannot take todos, or null. */
@Composable
private fun unusable(calendar: CalendarInfo): String? =
    when {
        calendar.linked -> stringResource(R.string.todos_cal_unusable_linked)
        calendar.tooLarge -> stringResource(R.string.todos_cal_unusable_large, calendar.items ?: 0)
        !calendar.writable -> stringResource(R.string.todos_cal_unusable_read_only)
        !calendar.holdsEvents -> stringResource(R.string.todos_cal_unusable_no_events)
        else -> null
    }

@Composable
private fun ScopeStep(
    form: ConnectForm,
    lists: List<TodoList>,
    actions: ConnectActions,
) {
    val fixed = form.link != null
    Text(stringResource(R.string.todos_cal_what_goes_in), style = MaterialTheme.typography.titleMedium)
    if (lists.isEmpty()) Text(stringResource(R.string.todos_cal_no_lists))
    lists.forEach { list ->
        Choice(
            form.listId == list.id,
            onClick = { actions.onEdit { it.copy(listId = list.id) } },
            enabled = !fixed,
            tag = CalendarTags.calendar("list-${list.id}"),
        ) { Text(list.name) }
    }
    OutlinedTextField(
        form.tag,
        { v -> actions.onEdit { it.copy(tag = v.removePrefix("#")) } },
        label = { Text(stringResource(R.string.todos_cal_tag)) },
        singleLine = true,
        enabled = !fixed,
        modifier = Modifier.fillMaxWidth(),
    )
    if (fixed) Text(stringResource(R.string.todos_cal_scope_fixed), style = MaterialTheme.typography.bodySmall)
    SwitchRow(stringResource(R.string.todos_cal_opt_keep_done), form.options.keepDone) { on ->
        actions.onEdit { it.copy(options = it.options.copy(keepDone = on)) }
    }
    SwitchRow(stringResource(R.string.todos_cal_opt_import), form.options.importNew) { on ->
        actions.onEdit { it.copy(options = it.options.copy(importNew = on)) }
    }
    Text(stringResource(R.string.todos_cal_opt_deleted), style = MaterialTheme.typography.titleSmall)
    Choice(
        form.options.onDeleted == "unschedule",
        onClick = { actions.onEdit { it.copy(options = it.options.copy(onDeleted = "unschedule")) } },
    ) { Text(stringResource(R.string.todos_cal_opt_unschedule)) }
    Choice(
        form.options.onDeleted == "delete",
        onClick = { actions.onEdit { it.copy(options = it.options.copy(onDeleted = "delete")) } },
    ) { Text(stringResource(R.string.todos_cal_opt_delete)) }
    Button(
        onClick = actions.onChooseScope,
        enabled = !form.busy && form.listId != null,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.CONTINUE),
    ) { Text(stringResource(if (form.busy) R.string.todos_cal_reading else R.string.todos_cal_continue)) }
}

/** The preview the person must read before anything is written to either side. */
@Composable
private fun ReviewStep(
    form: ConnectForm,
    actions: ConnectActions,
) {
    val preview = form.preview
    Text(stringResource(R.string.todos_cal_review_title), style = MaterialTheme.typography.titleMedium)
    if (preview == null) {
        Text(stringResource(if (form.busy) R.string.todos_cal_reading else R.string.todos_cal_review_missing))
        if (!form.busy) {
            OutlinedButton(
                onClick = actions.onRefreshPreview,
            ) { Text(stringResource(R.string.todos_retry)) }
        }
        return
    }
    if (form.previewChanged) Banner(stringResource(R.string.todos_cal_preview_changed), error = true)
    PreviewBody(preview, form, actions)
    val blockedByOther = (preview.otherConnection?.count ?: 0) > 0 && !form.besideOther
    Button(
        onClick = actions.onStart,
        enabled = !form.busy && !blockedByOther,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.START),
    ) { Text(stringResource(if (form.busy) R.string.todos_cal_reading else R.string.todos_cal_start)) }
    OutlinedButton(onClick = actions.onRefreshPreview, enabled = !form.busy, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.todos_cal_read_again))
    }
    Text(
        stringResource(R.string.todos_cal_nothing_written),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PreviewBody(
    preview: CalendarPreview,
    form: ConnectForm,
    actions: ConnectActions,
) {
    Text(pluralStringResource(R.plurals.todos_cal_pv_creates, preview.creates, preview.creates))
    if (preview.updates > 0) {
        Text(pluralStringResource(R.plurals.todos_cal_pv_updates, preview.updates, preview.updates))
    }
    if (preview.removes > 0) {
        Text(pluralStringResource(R.plurals.todos_cal_pv_removes, preview.removes, preview.removes))
    }
    if (preview.paired > 0) {
        Text(pluralStringResource(R.plurals.todos_cal_pv_paired, preview.paired, preview.paired))
    }
    if (preview.effects.isNotEmpty()) {
        Text(stringResource(R.string.todos_cal_pv_effects), style = MaterialTheme.typography.titleSmall)
        preview.effects.take(EFFECTS_SHOWN).forEach {
            Text(
                "${effectKindWords(it.kind)}: ${it.text.ifBlank { it.title }}",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (preview.effectsTotal > EFFECTS_SHOWN) {
            Text(stringResource(R.string.todos_cal_more, preview.effectsTotal - EFFECTS_SHOWN))
        }
    }
    preview.leftAlone.filter { it.count > 0 }.forEach { group ->
        Text(stringResource(R.string.todos_cal_left_group, leftAloneWords(group.reason), group.count))
        group.items.take(LEFT_ITEMS_SHOWN).forEach {
            Text(
                it.title.ifBlank { it.uid },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
    if (preview.importable > 0) {
        Text(stringResource(R.string.todos_cal_pv_existing), style = MaterialTheme.typography.titleSmall)
        Choice(form.existing == "leave", onClick = { actions.onEdit { it.copy(existing = "leave") } }) {
            Text(stringResource(R.string.todos_cal_pv_leave))
        }
        Choice(form.existing == "from_today", onClick = { actions.onEdit { it.copy(existing = "from_today") } }) {
            Text(stringResource(R.string.todos_cal_pv_from_today, preview.importable))
        }
    }
    Text(stringResource(R.string.todos_cal_pv_zone, preview.timezone))
    preview.zoneWarning?.let { Banner(it, error = true) }
    if (preview.sharedWith > 0) {
        Banner(
            pluralStringResource(R.plurals.todos_cal_pv_shared, preview.sharedWith, preview.sharedWith),
            error = true,
        )
    }
    preview.otherConnection?.takeIf { it.count > 0 }?.let { other ->
        Banner(stringResource(R.string.todos_cal_pv_other, other.count, other.newest.orEmpty()), error = true)
        Row(
            Modifier.selectable(form.besideOther, role = Role.Checkbox) {
                actions.onEdit { it.copy(besideOther = !it.besideOther) }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(form.besideOther, onCheckedChange = null)
            Text(stringResource(R.string.todos_cal_pv_beside), modifier = Modifier.padding(start = 8.dp))
        }
    }
    preview.guard?.let { Banner(stringResource(R.string.todos_cal_pv_guard, it), error = true) }
}

@Composable
private fun Choice(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tag: String? = null,
    content: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .let { if (tag != null) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Column(Modifier.padding(start = 8.dp)) { content() }
    }
}

@Composable
private fun SwitchRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, modifier = Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

private const val SUGGESTIONS_SHOWN = 3
private const val EFFECTS_SHOWN = 20
private const val LEFT_ITEMS_SHOWN = 5
