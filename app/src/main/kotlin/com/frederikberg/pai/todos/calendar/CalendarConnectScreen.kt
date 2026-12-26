package com.frederikberg.pai.todos.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarInfo
import com.frederikberg.pai.contract.CalendarOverview
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.kit.todos.CalendarFailure
import com.frederikberg.pai.kit.todos.CalendarRows
import com.frederikberg.pai.kit.todos.ConnectForm
import com.frederikberg.pai.kit.todos.ConnectStep
import com.frederikberg.pai.kit.todos.PreviewStale
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

/** What a press in the connect flow does. */
class ConnectActions(
    val onEdit: ((ConnectForm) -> ConnectForm) -> Unit,
    val onSignIn: (String) -> Unit,
    val onUseAccount: (CalendarAccount) -> Unit,
    val onRemoveAccount: (CalendarAccount) -> Unit,
    val onRenewPassword: (String) -> Unit,
    val onReloadCalendars: () -> Unit,
    val onChooseCalendar: () -> Unit,
    val onChooseScope: () -> Unit,
    val onChooseExisting: (String) -> Unit,
    val onRefreshPreview: () -> Unit,
    val onStart: () -> Unit,
    val onBack: () -> Unit,
    val onLeave: () -> Unit,
)

/** What the connect flow reads of the section: the accounts and links (for the account step) and the tags of the lists. */
class ConnectContext(
    val lists: List<TodoList>,
    val tags: List<TodoTag>,
    val overview: CalendarOverview?,
)

/**
 * The four steps of connecting a calendar. The password lives here, in this screen's memory only (never saved
 * with the instance state), and is dropped when the server refused it and when it was accepted.
 */
@Composable
fun CalendarConnectScreen(
    form: ConnectForm,
    context: ConnectContext,
    actions: ConnectActions,
) {
    var password by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    LaunchedEffect(form.account) { if (form.account != null) password = "" }
    val leaves = form.step == ConnectStep.Account || (form.step == ConnectStep.Calendar && form.fromAccount)
    // Leaving the sign-in step throws away what was typed, so it asks once when anything was.
    val typed =
        form.step == ConnectStep.Account &&
            (password.isNotEmpty() || form.url.isNotBlank() || form.username.isNotBlank())
    val back = {
        if (typed) {
            asking = true
        } else if (leaves) {
            actions.onLeave()
        } else {
            actions.onBack()
        }
    }
    BackHandler(onBack = back)
    if (asking) {
        PaiDialog(
            stringResource(R.string.todos_cal_leave_title),
            stringResource(R.string.todos_cal_leave_body),
            stringResource(R.string.todos_cal_leave_confirm),
            stringResource(R.string.todos_cal_leave_stay),
            {
                asking = false
                actions.onLeave()
            },
            { asking = false },
            confirmModifier = Modifier.testTag(CalendarTags.LEAVE_CONFIRM),
        )
    }
    PaiScaffold(
        topBar = {
            PushedBar(
                stringResource(R.string.todos_cal_connect_title),
                back,
                subtitle = stringResource(R.string.todos_cal_step, form.step.ordinal + 1),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (form.step) {
                ConnectStep.Account ->
                    AccountStep(form, context.overview, password, { password = it }, actions)
                ConnectStep.Calendar -> CalendarStep(form, actions)
                ConnectStep.Scope -> ScopeStep(form, context, actions)
                ConnectStep.Review -> ReviewStep(form, context, actions)
            }
        }
    }
}

private enum class Provider(
    val label: Int,
    val note: Int,
    val host: String? = null,
) {
    ICloud(R.string.todos_cal_icloud, R.string.todos_cal_icloud_note, "caldav.icloud.com"),
    Fastmail(R.string.todos_cal_fastmail, R.string.todos_cal_fastmail_note, "caldav.fastmail.com"),
    Nextcloud(R.string.todos_cal_nextcloud, R.string.todos_cal_nextcloud_note),
    Other(R.string.todos_cal_other, R.string.todos_cal_address_note),
    ;

    companion object {
        fun of(address: String): Provider? = entries.firstOrNull { it.host == address && it.host != null }
    }
}

@Composable
private fun AccountStep(
    form: ConnectForm,
    overview: CalendarOverview?,
    password: String,
    onPassword: (String) -> Unit,
    actions: ConnectActions,
) {
    val accounts = overview?.accounts.orEmpty()
    val usable = accounts.filter { it.state.isOk }
    val unused = accounts.filter { a -> overview?.links.orEmpty().none { it.accountId == a.id } }
    val limit = overview?.limits?.accounts ?: 0
    val full = limit > 0 && accounts.size >= limit
    val addressFocus = remember { FocusRequester() }
    val passwordFocus = remember { FocusRequester() }
    // Focus follows what is wrong: the password after a refused sign-in (emptied, the one case where it was wrong),
    // the address after any other refusal; on first showing, the address.
    LaunchedEffect(full, usable.isEmpty()) {
        if (!full &&
            usable.isEmpty()
        ) {
            runCatching { addressFocus.requestFocus() }
        }
    }
    LaunchedEffect(form.failure) {
        val failure = form.failure ?: return@LaunchedEffect
        if (failure.code == SIGN_IN_REFUSED) {
            onPassword("")
            runCatching { passwordFocus.requestFocus() }
        } else {
            runCatching { addressFocus.requestFocus() }
        }
    }
    if (usable.isNotEmpty()) {
        Text(stringResource(R.string.todos_cal_accounts_known), style = PaiType.label)
        usable.forEach { account ->
            PaiButton(
                CalendarRows.accountName(account),
                { actions.onUseAccount(account) },
                enabled = !form.busy,
                modifier = Modifier.fillMaxWidth().testTag(CalendarTags.account(account.id)),
                style = PaiButtonStyle.Soft,
            )
        }
        if (!full) Text(stringResource(R.string.todos_cal_accounts_or))
    }
    if (full) {
        Banner(pluralStringResource(R.plurals.todos_cal_accounts_full, limit, limit), error = true)
        val removeHint =
            if (unused.isNotEmpty()) R.string.todos_cal_accounts_full_remove else R.string.todos_cal_accounts_full_none
        Text(stringResource(removeHint))
        unused.forEach { account ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(CalendarRows.accountName(account), modifier = Modifier.weight(1f))
                PaiButton(
                    stringResource(R.string.todos_cal_remove_account),
                    { actions.onRemoveAccount(account) },
                    style = PaiButtonStyle.Text,
                )
            }
        }
        return
    }
    var suggestion by remember { mutableStateOf<String?>(null) }
    val ready = form.url.isNotBlank() && form.username.isNotBlank() && password.isNotEmpty() && !form.busy
    var provider by rememberSaveable { mutableStateOf(Provider.of(form.url)) }
    ChipRow {
        Provider.entries.forEach { choice ->
            PaiChip(
                stringResource(choice.label),
                Modifier.testTag(CalendarTags.provider(choice.name)),
                selected = provider == choice,
            ) {
                provider = choice
                suggestion = choice.host ?: ""
                actions.onEdit { it.copy(url = choice.host ?: "") }
            }
        }
    }
    PaiField(
        form.url,
        { v -> actions.onEdit { it.copy(url = v) } },
        stringResource(R.string.todos_cal_address_hint),
        Modifier.focusRequester(addressFocus).testTag(CalendarTags.ADDRESS),
        revision = suggestion,
        label = stringResource(R.string.todos_cal_address),
        keyboardOptions = asTyped(KeyboardType.Uri),
    )
    // The reason sits under the field it is about, where the keyboard does not cover it.
    val failure = form.failure
    if (failure != null && failure.code != SIGN_IN_REFUSED) Problem(failure)
    val suggested = overview?.suggestedHosts.orEmpty()
    if (suggested.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            suggested.take(SUGGESTIONS_SHOWN).forEach { host ->
                PaiChip(host) {
                    suggestion = host
                    actions.onEdit { it.copy(url = host) }
                }
            }
        }
    }
    Text(
        stringResource(provider?.note ?: R.string.todos_cal_address_note),
        style = PaiType.body2,
        color = PaiColors.current.on2,
    )
    PaiField(
        form.username,
        { v -> actions.onEdit { it.copy(username = v) } },
        "",
        Modifier.testTag(CalendarTags.USER),
        label = stringResource(R.string.todos_cal_user),
        keyboardOptions = asTyped(KeyboardType.Email),
    )
    PasswordField(password, onPassword, ready, focus = passwordFocus) { actions.onSignIn(password) }
    if (failure != null && failure.code == SIGN_IN_REFUSED) Problem(failure)
    Text(
        stringResource(R.string.todos_cal_password_help),
        style = PaiType.body2,
        color = PaiColors.current.on2,
    )
    PaiButton(
        stringResource(if (form.busy) R.string.todos_cal_signing_in else R.string.todos_cal_sign_in),
        { actions.onSignIn(password) },
        enabled = ready,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.SIGN_IN),
    )
}

/**
 * A password field that is write-only: masked, no suggestions, never read back from anywhere. Show reveals it for as
 * long as the person asks, because the typing is the only moment a typo can be seen.
 */
@Composable
internal fun PasswordField(
    value: String,
    onValue: (String) -> Unit,
    canSubmit: Boolean,
    tag: String = CalendarTags.PASSWORD,
    focus: FocusRequester? = null,
    onSubmit: () -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.End) {
        PaiField(
            value,
            onValue,
            "",
            (if (focus != null) Modifier.focusRequester(focus) else Modifier).testTag(tag),
            // Emptied by the screen after a refusal, also while the cursor is in it.
            revision = value.isEmpty(),
            label = stringResource(R.string.todos_cal_password),
            secure = !shown,
            keyboardOptions =
                KeyboardOptions(
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
            onKeyboardAction = { if (canSubmit) onSubmit() },
        )
        PaiButton(
            stringResource(if (shown) R.string.todos_cal_password_hide else R.string.todos_cal_password_show),
            { shown = !shown },
            modifier = Modifier.testTag(CalendarTags.PASSWORD_TOGGLE),
            style = PaiButtonStyle.Text,
        )
    }
}

/** A value sent as typed: no capital letter at its start, no correction to a word. */
private fun asTyped(type: KeyboardType) =
    KeyboardOptions(
        capitalization = KeyboardCapitalization.None,
        autoCorrectEnabled = false,
        keyboardType = type,
        imeAction = ImeAction.Next,
    )

/** The refusal of the last press, in words, in the colour of an error. */
@Composable
private fun Problem(
    failure: CalendarFailure,
    passwordOnly: Boolean = false,
) {
    Text(
        failureWords(failure, passwordOnly),
        color = PaiColors.current.red.text,
        modifier = Modifier.testTag(CalendarTags.ERROR),
    )
}

@Composable
private fun CalendarStep(
    form: ConnectForm,
    actions: ConnectActions,
) {
    val account = form.account
    if (account != null) {
        Text(
            stringResource(R.string.todos_cal_signed_in, account.username, account.hosts.joinToString(", ")),
            style = PaiType.body,
        )
    }
    // A stored password the server now refuses is asked for here, in place, and the list is read again.
    if (account != null && form.failure?.code == SIGN_IN_REFUSED && form.calendars.isEmpty()) {
        RenewPassword(account, form, actions)
        return
    }
    Text(stringResource(R.string.todos_cal_which), style = PaiType.title)
    val newChosen = form.chosen == null
    val recommended = CalendarRows.recommended(form.calendars)
    if (form.created == null) {
        Choice(newChosen, onClick = { actions.onEdit { it.copy(chosen = null) } }, tag = CalendarTags.calendar("new")) {
            Column {
                Text(stringResource(R.string.todos_cal_new_calendar))
                val empty = stringResource(R.string.todos_cal_new_empty)
                val sub = if (recommended == null) "$empty ${stringResource(R.string.todos_cal_recommended)}" else empty
                Text(sub, style = PaiType.body2)
            }
        }
        if (newChosen) {
            PaiField(
                form.newName,
                { v -> actions.onEdit { it.copy(newName = v) } },
                "",
                Modifier.padding(start = 36.dp),
                label = stringResource(R.string.todos_cal_new_name),
            )
            Text(
                stringResource(R.string.todos_cal_new_note),
                style = PaiType.body2,
                modifier = Modifier.padding(start = 36.dp),
            )
        }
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
                if (calendar.url == form.created?.url) {
                    Text(stringResource(R.string.todos_cal_made_before), style = PaiType.body2)
                }
                calendar.items?.let {
                    Text(
                        pluralStringResource(R.plurals.todos_cal_items, it, it),
                        style = PaiType.body2,
                    )
                }
                why?.let {
                    Text(
                        it,
                        style = PaiType.body2,
                        color = PaiColors.current.red.text,
                    )
                }
                if (calendar.sharedWith > 0) {
                    Text(
                        pluralStringResource(R.plurals.todos_cal_shared, calendar.sharedWith, calendar.sharedWith),
                        style = PaiType.body2,
                    )
                }
                if (calendar.todoEvents > 0) {
                    val earlier =
                        pluralStringResource(R.plurals.todos_cal_earlier, calendar.todoEvents, calendar.todoEvents)
                    val sub =
                        if (calendar.url ==
                            recommended?.url
                        ) {
                            "$earlier ${stringResource(R.string.todos_cal_recommended)}"
                        } else {
                            earlier
                        }
                    Text(sub, style = PaiType.body2)
                }
                val items = calendar.items ?: 0
                if (form.chosen == calendar.url && calendar.url != form.created?.url && items > calendar.todoEvents) {
                    Text(
                        pluralStringResource(R.plurals.todos_cal_holds_title, items, calendar.name, items),
                        style = PaiType.body2,
                    )
                    Text(
                        stringResource(
                            if (calendar.todoEvents >
                                0
                            ) {
                                R.string.todos_cal_holds_body_earlier
                            } else {
                                R.string.todos_cal_holds_body
                            },
                        ),
                        style = PaiType.body2,
                    )
                }
            }
        }
    }
    form.failure?.let { Problem(it) }
    if (form.calendars.isEmpty() && form.failure != null) {
        PaiButton(
            stringResource(R.string.todos_retry),
            actions.onReloadCalendars,
            style = PaiButtonStyle.Text,
        )
    }
    val canContinue =
        !form.busy &&
            (if (newChosen) form.newName.isNotBlank() else form.chosenCalendar?.let { unusable(it) == null } == true)
    PaiButton(
        stringResource(R.string.todos_cal_continue),
        actions.onChooseCalendar,
        enabled = canContinue,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.CONTINUE),
    )
}

/** The stored password was refused at step 2: the new one is typed here and the calendars are read again. */
@Composable
private fun RenewPassword(
    account: CalendarAccount,
    form: ConnectForm,
    actions: ConnectActions,
) {
    var password by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(form.failure) {
        password = ""
        runCatching { focus.requestFocus() }
    }
    Text(stringResource(R.string.todos_cal_pw_refused_title), style = PaiType.title)
    Text(stringResource(R.string.todos_cal_pw_refused_body, CalendarRows.accountName(account)))
    val ready = password.isNotEmpty() && !form.busy
    PasswordField(password, {
        password = it
    }, ready, CalendarTags.NEW_PASSWORD, focus) { actions.onRenewPassword(password) }
    form.failure?.let { Problem(it, passwordOnly = true) }
    PaiButton(
        stringResource(R.string.todos_cal_update_password),
        { actions.onRenewPassword(password) },
        enabled = ready,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.PASSWORD_SAVE),
    )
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
    context: ConnectContext,
    actions: ConnectActions,
) {
    val created = form.created
    if (created != null && form.chosen == created.url) {
        Banner(stringResource(R.string.todos_cal_created_note, created.name), error = false)
    }
    Text(stringResource(R.string.todos_cal_what_goes_in), style = PaiType.title)
    if (context.lists.isEmpty()) Text(stringResource(R.string.todos_cal_no_lists))
    context.lists.forEach { list ->
        Choice(
            form.listId == list.id,
            onClick = { actions.onEdit { it.copy(listId = list.id) } },
            tag = CalendarTags.calendar("list-${list.id}"),
        ) { Text(list.name) }
    }
    var picked by remember { mutableStateOf<String?>(null) }
    val inList = context.tags.filter { it.listId == form.listId }
    val key = CalendarRows.tagKey(form.tag)
    val unknownTag = key.isNotEmpty() && CalendarRows.matchingTag(context.tags, form.listId, form.tag) == null
    PaiField(
        form.tag,
        { v -> actions.onEdit { it.copy(tag = v.removePrefix("#")) } },
        "",
        Modifier.testTag(CalendarTags.TAG),
        revision = picked,
        label = stringResource(R.string.todos_cal_tag),
    )
    if (unknownTag) {
        Text(
            stringResource(R.string.todos_cal_tag_unknown, form.tag.trim()),
            style = PaiType.body2,
            color = PaiColors.current.red.text,
            modifier = Modifier.testTag(CalendarTags.TAG_UNKNOWN),
        )
    }
    if (inList.isEmpty()) {
        Text(stringResource(R.string.todos_cal_tag_none), style = PaiType.body2)
    }
    val matching = inList.filter { it.name.lowercase().let { n -> key in n && n != key } }
    // A word the list has no tag for still leaves its tags to pick from.
    val suggestions = (matching.ifEmpty { if (unknownTag) inList else emptyList() }).take(TAG_SUGGESTIONS)
    if (suggestions.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.forEach { tag ->
                PaiChip(tag.name, Modifier.testTag(CalendarTags.tag(tag.name))) {
                    picked = tag.name
                    actions.onEdit { it.copy(tag = tag.name) }
                }
            }
        }
    }
    SwitchRow(stringResource(R.string.todos_cal_opt_keep_done), form.options.keepDone) { on ->
        actions.onEdit { it.copy(options = it.options.copy(keepDone = on)) }
    }
    SwitchRow(stringResource(R.string.todos_cal_opt_import), form.options.importNew) { on ->
        actions.onEdit { it.copy(options = it.options.copy(importNew = on)) }
    }
    Text(stringResource(R.string.todos_cal_opt_deleted), style = PaiType.label)
    Choice(
        form.options.onDeleted == "unschedule",
        onClick = { actions.onEdit { it.copy(options = it.options.copy(onDeleted = "unschedule")) } },
    ) { Text(stringResource(R.string.todos_cal_opt_unschedule)) }
    Choice(
        form.options.onDeleted == "delete",
        onClick = { actions.onEdit { it.copy(options = it.options.copy(onDeleted = "delete")) } },
    ) { Text(stringResource(R.string.todos_cal_opt_delete)) }
    form.failure?.let { Problem(it) }
    PaiButton(
        stringResource(if (form.busy) R.string.todos_cal_reading else R.string.todos_cal_continue),
        actions.onChooseScope,
        enabled = !form.busy && form.listId != null && !unknownTag,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.CONTINUE),
    )
}

/** The preview the person must read before anything is written to either side. */
@Composable
private fun ReviewStep(
    form: ConnectForm,
    context: ConnectContext,
    actions: ConnectActions,
) {
    val preview = form.preview
    Banner(stringResource(R.string.todos_cal_review_title), error = false)
    val calendar = form.link?.calendarName?.takeIf { it.isNotBlank() } ?: form.chosenCalendar?.name
    val list = context.lists.firstOrNull { it.id == form.listId }?.name
    if (calendar != null && list != null) {
        val tag =
            form.tag
                .trim()
                .trimStart('#', '@')
                .trim()
        Text(
            if (tag.isEmpty()) {
                stringResource(R.string.todos_cal_pv_scope, calendar, list)
            } else {
                stringResource(R.string.todos_cal_pv_scope_tag, calendar, list, tag)
            },
        )
    }
    if (preview == null) {
        Text(stringResource(if (form.busy) R.string.todos_cal_reading else R.string.todos_cal_review_missing))
        form.failure?.let { Problem(it) }
        if (!form.busy) {
            PaiButton(
                stringResource(R.string.todos_retry),
                actions.onRefreshPreview,
                style = PaiButtonStyle.Soft,
            )
        }
        return
    }
    when (form.stale) {
        PreviewStale.Moved -> {
            Text(stringResource(R.string.todos_cal_pv_moved_title), style = PaiType.label)
            Banner(stringResource(R.string.todos_cal_preview_changed), error = true)
        }
        PreviewStale.Chosen -> {
            Text(stringResource(R.string.todos_cal_pv_chosen_title), style = PaiType.label)
            Banner(stringResource(R.string.todos_cal_pv_chosen_body), error = false)
        }
        null -> Unit
    }
    PreviewBody(preview, held = false, scope = form.link?.id.orEmpty())
    ExistingChoice(form, actions)
    preview.otherConnection?.takeIf { it.count > 0 }?.let {
        PaiGroup {
            PaiSwitchRow(
                stringResource(R.string.todos_cal_pv_beside),
                form.besideOther,
                { on -> actions.onEdit { f -> f.copy(besideOther = on) } },
            )
        }
    }
    val blockedByOther = (preview.otherConnection?.count ?: 0) > 0 && !form.besideOther
    form.failure?.let { Problem(it) }
    PaiButton(
        stringResource(if (form.busy) R.string.todos_cal_reading else R.string.todos_cal_start),
        actions.onStart,
        enabled = !form.busy && !blockedByOther,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.START),
    )
    PaiButton(
        stringResource(R.string.todos_cal_read_again),
        actions.onRefreshPreview,
        enabled = !form.busy,
        modifier = Modifier.fillMaxWidth(),
        style = PaiButtonStyle.Soft,
    )
    PaiButton(
        stringResource(R.string.todos_cal_back_scope),
        actions.onBack,
        enabled = !form.busy,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.BACK_SCOPE),
        style = PaiButtonStyle.Soft,
    )
    PaiButton(
        stringResource(R.string.todos_cal_discard),
        actions.onLeave,
        enabled = !form.busy,
        modifier = Modifier.testTag(CalendarTags.DISCARD),
        style = PaiButtonStyle.Text,
    )
    Text(
        stringResource(R.string.todos_cal_discard_note),
        style = PaiType.body2,
        color = PaiColors.current.on2,
    )
}

/**
 * What happens to the events already in the calendar. The choice stays on screen once offered, also when the preview
 * drawn for it has nothing left to import; choosing reads the preview again, so its list shows the todos it would make.
 */
@Composable
private fun ExistingChoice(
    form: ConnectForm,
    actions: ConnectActions,
) {
    if (form.offered <= 0) {
        // A calendar made a moment ago holds nothing, so there is nothing to leave alone.
        if (form.created?.url != form.chosen) {
            Text(stringResource(R.string.todos_cal_pv_left_alone))
        }
        return
    }
    Text(stringResource(R.string.todos_cal_pv_existing), style = PaiType.label)
    Choice(
        form.existing == "leave",
        onClick = { actions.onChooseExisting("leave") },
        enabled = !form.busy,
        tag = CalendarTags.EXISTING_LEAVE,
    ) { Text(stringResource(R.string.todos_cal_pv_leave)) }
    Choice(
        form.existing == "from_today",
        onClick = { actions.onChooseExisting("from_today") },
        enabled = !form.busy,
        tag = CalendarTags.EXISTING_FROM_TODAY,
    ) { Text(stringResource(R.string.todos_cal_pv_from_today, form.offered)) }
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
            .let { if (tag != null) it.testTag(tag) else it }
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else DISABLED),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PaiRadio(selected)
        Column(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) { content() }
    }
}

@Composable
private fun SwitchRow(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    PaiGroup { PaiSwitchRow(text, checked, onChange) }
}

private const val SIGN_IN_REFUSED = "calendar_sign_in"
private const val DISABLED = 0.5f
private const val SUGGESTIONS_SHOWN = 3
private const val TAG_SUGGESTIONS = 8
