package com.frederikberg.pai.todos.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarLinkState
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.kit.todos.CalendarFailure
import com.frederikberg.pai.kit.todos.CalendarRows
import com.frederikberg.pai.kit.todos.CalendarState
import com.frederikberg.pai.todos.TodosTopBar
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object CalendarTags {
    const val SCREEN = "todos-calendar"
    const val EMPTY = "todos-calendar-empty"
    const val CONNECT = "todos-calendar-connect"
    const val RETRY = "todos-calendar-retry"
    const val ADDRESS = "todos-calendar-address"
    const val USER = "todos-calendar-user"
    const val PASSWORD = "todos-calendar-password"
    const val SIGN_IN = "todos-calendar-sign-in"
    const val CONTINUE = "todos-calendar-continue"
    const val START = "todos-calendar-start"
    const val ERROR = "todos-calendar-error"
    const val NEW_PASSWORD = "todos-calendar-new-password"
    const val PASSWORD_SAVE = "todos-calendar-password-save"
    const val SHOW_ALL = "todos-calendar-show-all"
    const val TAG = "todos-calendar-tag"
    const val TAG_UNKNOWN = "todos-calendar-tag-unknown"
    const val BACK_SCOPE = "todos-calendar-back-scope"
    const val DISCARD = "todos-calendar-discard"
    const val EXISTING_LEAVE = "todos-calendar-existing-leave"
    const val EXISTING_FROM_TODAY = "todos-calendar-existing-from-today"
    const val UNDO_SINCE_LIST = "todos-calendar-undo-since-list"
    const val UNDO_SINCE_COUNTS = "todos-calendar-undo-since-counts"
    const val REMOVE_CONFIRM = "todos-calendar-remove-confirm"
    const val LEAVE_CONFIRM = "todos-calendar-leave-confirm"
    const val PASSWORD_TOGGLE = "todos-calendar-password-toggle"
    const val CARD_PASSWORD = "todos-calendar-card-password"
    const val STALLED = "todos-calendar-stalled"

    fun account(id: String) = "todos-calendar-account-$id"

    fun tag(name: String) = "todos-calendar-tag-$name"

    fun link(id: String) = "todos-calendar-link-$id"

    fun sync(id: String) = "todos-calendar-sync-$id"

    fun pause(id: String) = "todos-calendar-pause-$id"

    fun disconnect(id: String) = "todos-calendar-disconnect-$id"

    fun apply(id: String) = "todos-calendar-apply-$id"

    fun keepTodos(id: String) = "todos-calendar-keep-$id"

    fun undoLine(id: String) = "todos-calendar-undo-line-$id"

    fun undone(id: String) = "todos-calendar-undone-$id"

    fun makeTodo(uid: String) = "todos-calendar-make-todo-$uid"

    fun calendar(url: String) = "todos-calendar-choice-$url"
}

/** What a press in the Calendar section does; the route wires each to the store. */
class CalendarActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onConnect: () -> Unit,
    val onResume: (CalendarLink) -> Unit,
    val onUseAccount: (CalendarAccount) -> Unit,
    val onSync: (CalendarLink) -> Unit,
    val onPause: (CalendarLink, Boolean) -> Unit,
    val onDisconnect: (CalendarLink) -> Unit,
    val onSettle: (CalendarLink, Boolean) -> Unit,
    val onMakeTodo: (CalendarLink, String) -> Unit,
    val onLoadActivity: (CalendarLink) -> Unit,
    val onUndoLine: (CalendarLink, CalendarActivityLine) -> Unit,
    val onUndoSince: (CalendarLink) -> Unit,
    val onNewPassword: (CalendarAccount) -> Unit,
    val onRemoveAccount: (CalendarAccount) -> Unit,
    val onDismissFailure: (String) -> Unit,
    /** The link's Recent changes were unfolded because todos were just changed in bulk. */
    val onRevealed: () -> Unit = {},
)

/** The Calendar section of Todos: the person's accounts and links, and what each link is doing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    state: CalendarState,
    listNames: Map<String, String>,
    now: Instant,
    actions: CalendarActions,
) {
    Scaffold(topBar = { TodosTopBar(stringResource(R.string.todos_cal_title), actions.onBack) }) { padding ->
        val overview = state.overview
        val failed = state.failed
        when {
            overview == null && failed != null ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp)
                        .testTag(CalendarTags.SCREEN),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.todos_cal_load_failed))
                    Text(failureWords(failed), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = actions.onRetry, modifier = Modifier.testTag(CalendarTags.RETRY)) {
                        Text(stringResource(R.string.todos_retry))
                    }
                }
            overview == null ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp)
                        .testTag(CalendarTags.SCREEN),
                ) {
                    Text(stringResource(R.string.todos_cal_loading))
                }
            else -> {
                val usedAccounts = overview.links.map { it.accountId }.toSet()
                val zone = remember(overview.timezone) { CalendarRows.zoneOf(overview.timezone) }
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding).testTag(CalendarTags.SCREEN),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (overview.links.isEmpty()) {
                        item(key = "empty") { EmptyState(actions.onConnect) }
                    }
                    val unused = overview.accounts.filter { it.id !in usedAccounts }
                    items(overview.links, key = { "l-${it.id}" }) { link ->
                        val account = overview.accounts.firstOrNull { it.id == link.accountId }
                        LinkCard(link, account, listNames[link.listId], state, now, zone, actions)
                    }
                    // Below the running connections: an idle account must not push them off the first screen.
                    if (unused.isNotEmpty()) {
                        item(key = "unused") {
                            Text(
                                stringResource(R.string.todos_cal_unused_heading),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                    items(unused, key = { "a-${it.id}" }) { UnusedAccount(it, state, actions) }
                    if (overview.links.isNotEmpty()) {
                        item(key = "help") {
                            Text(
                                stringResource(R.string.todos_cal_help),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (overview.links.size < overview.limits.links) {
                            item(key = "another") {
                                OutlinedButton(
                                    onClick = actions.onConnect,
                                    modifier = Modifier.fillMaxWidth().testTag(CalendarTags.CONNECT),
                                ) { Text(stringResource(R.string.todos_cal_connect_another)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onConnect: () -> Unit) {
    Column(Modifier.fillMaxWidth().testTag(CalendarTags.EMPTY), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.todos_cal_empty_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.todos_cal_empty_body))
        Button(onClick = onConnect, modifier = Modifier.testTag(CalendarTags.CONNECT)) {
            Text(stringResource(R.string.todos_cal_connect))
        }
        Text(
            stringResource(R.string.todos_cal_empty_providers),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.todos_cal_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** An account no link uses: kept so a link can be made on it, removable. */
@Composable
private fun UnusedAccount(
    account: CalendarAccount,
    state: CalendarState,
    actions: CalendarActions,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(CalendarRows.accountName(account), style = MaterialTheme.typography.titleMedium)
            AccountProblem(account, actions)
            state.failures[account.id]?.let { Failure(account.id, it, actions) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (account.state.isOk) {
                    Button(onClick = { actions.onUseAccount(account) }, enabled = account.id !in state.busy) {
                        Text(stringResource(R.string.todos_cal_choose_calendar))
                    }
                }
                TextButton(onClick = { actions.onRemoveAccount(account) }, enabled = account.id !in state.busy) {
                    Text(stringResource(R.string.todos_cal_remove_account))
                }
            }
            Text(
                stringResource(R.string.todos_cal_remove_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AccountProblem(
    account: CalendarAccount,
    actions: CalendarActions,
) {
    if (account.state.isOk) return
    val who = CalendarRows.accountName(account)
    val words =
        when (account.state.raw) {
            "sign_in_refused" -> stringResource(R.string.todos_cal_account_sign_in, who)
            "unreachable" ->
                stringResource(R.string.todos_cal_account_unreachable, who) +
                    account.lastError?.let { " $it" }.orEmpty()
            else ->
                stringResource(
                    R.string.todos_cal_account_refused,
                    who,
                    account.lastError ?: stringResource(R.string.todos_cal_err_generic_refused),
                )
        }
    Banner(words, error = true)
    if (account.state.raw == "sign_in_refused") {
        Button(onClick = { actions.onNewPassword(account) }, modifier = Modifier.testTag(CalendarTags.NEW_PASSWORD)) {
            Text(stringResource(R.string.todos_cal_update_password))
        }
    }
}

@Composable
private fun LinkCard(
    link: CalendarLink,
    account: CalendarAccount?,
    listName: String?,
    state: CalendarState,
    now: Instant,
    zone: ZoneId,
    actions: CalendarActions,
) {
    val busy = link.id in state.busy
    Card(
        Modifier.fillMaxWidth().testTag(CalendarTags.link(link.id)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.todos_cal_card_title, link.calendarName),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                StateWord(link)
            }
            val tag = link.tag
            val scope =
                if (tag != null) {
                    stringResource(R.string.todos_cal_scope_tag, listName.orEmpty(), tag)
                } else {
                    stringResource(R.string.todos_cal_scope, listName.orEmpty())
                }
            Text(scope, style = MaterialTheme.typography.bodyMedium)
            account?.let {
                Text(
                    stringResource(R.string.todos_cal_account_line, CalendarRows.accountName(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AccountProblem(it, actions)
            }
            Standing(link, account, state, now, actions, busy)
            state.failures[link.id]?.let { Failure(link.id, it, actions) }
            if (link.state != CalendarLinkState.Preview) Counts(link)
            LinkActions(link, account, busy, actions)
            if (link.state != CalendarLinkState.Preview) {
                HeldPairs(link)
                LeftAloneGroups(
                    link.leftAlone,
                    scope = link.id,
                    busy = busy || link.state != CalendarLinkState.Active,
                    onMake = { actions.onMakeTodo(link, it) },
                )
                Activity(link, state.activity[link.id], zone, state.reveal == link.id, actions)
            }
            DisconnectButton(link, busy, actions)
        }
    }
}

/** The state of a connection as one word beside its name, coloured when it needs the person. */
@Composable
private fun StateWord(link: CalendarLink) {
    val (res, needsYou) =
        when {
            CalendarRows.stalled(link) -> R.string.todos_cal_stalled_word to true
            link.state == CalendarLinkState.Active -> R.string.todos_cal_state_syncing to false
            link.state == CalendarLinkState.Paused -> R.string.todos_cal_state_paused to false
            link.state == CalendarLinkState.Preview -> R.string.todos_cal_state_not_started to false
            link.state == CalendarLinkState.Closing -> R.string.todos_cal_state_removing to false
            else -> R.string.todos_cal_state_stopped to true
        }
    Text(
        stringResource(res),
        style = MaterialTheme.typography.labelLarge,
        color = if (needsYou) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** What the link is doing now, and for a stopped one why and what the person can do. */
@Composable
private fun Standing(
    link: CalendarLink,
    account: CalendarAccount?,
    state: CalendarState,
    now: Instant,
    actions: CalendarActions,
    busy: Boolean,
) {
    when (link.state) {
        CalendarLinkState.Active -> {
            val ago = CalendarRows.checkedAgo(link, now)
            val stalled = CalendarRows.stalled(link)
            val failing = CalendarRows.failing(link)
            val problem = failing || stalled
            // "Up to date" claims nothing is owed either way: with writes waiting it says only when the last check ran.
            Text(
                when {
                    ago == null ->
                        stringResource(
                            if (problem) R.string.todos_cal_never_ok else R.string.todos_cal_never_checked,
                        )
                    problem -> stringResource(R.string.todos_cal_last_ok, ago)
                    link.counts.waiting > 0 ->
                        pluralStringResource(
                            R.plurals.todos_cal_waiting_checked,
                            link.counts.waiting,
                            link.counts.waiting,
                            ago,
                        )
                    else -> stringResource(R.string.todos_cal_in_step, ago)
                },
            )
            if (stalled) {
                Stalled(link)
            } else if (failing) {
                Banner(stringResource(R.string.todos_cal_check_failed, link.lastError.orEmpty()), true)
            }
            // Without a failure the waiting count is already in the first line.
            if (link.counts.waiting > 0 && problem) {
                Text(
                    pluralStringResource(R.plurals.todos_cal_waiting, link.counts.waiting, link.counts.waiting),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        CalendarLinkState.Preview -> {
            Banner(stringResource(R.string.todos_cal_not_started), error = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { actions.onResume(link) }, enabled = !busy) {
                    Text(stringResource(R.string.todos_cal_review_start))
                }
            }
        }
        CalendarLinkState.Paused -> Banner(stringResource(R.string.todos_cal_paused), error = false)
        CalendarLinkState.Held -> Held(link, state.holdPreviews[link.id], account, actions, busy)
        CalendarLinkState.Broken -> Banner(brokenWords(link.broken), error = true)
        CalendarLinkState.Closing ->
            Banner(
                link.closingLeft?.let { stringResource(R.string.todos_cal_closing_left, it) }
                    ?: stringResource(R.string.todos_cal_closing),
                error = false,
            )
        else -> Banner(stringResource(R.string.todos_cal_unknown_state, link.state.raw), error = true)
    }
}

/** A link that finished no sync for hours: what it means and what to do, by whether the last try failed. */
@Composable
private fun Stalled(link: CalendarLink) {
    val error = link.lastError?.takeIf { it.isNotBlank() }
    Column(Modifier.testTag(CalendarTags.STALLED), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.todos_cal_stalled_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.error,
        )
        Banner(
            if (error != null) {
                stringResource(R.string.todos_cal_stalled_next, error)
            } else {
                stringResource(R.string.todos_cal_stalled_idle)
            },
            error = true,
        )
    }
}

/**
 * A stopped link: the server's sentence, what the stop needs from the person, and for a guard or a taken calendar the
 * stopped plan with the ways out. Keeping the todos is the safe choice and comes first; the other button says what it
 * would do to the todos.
 */
@Composable
private fun Held(
    link: CalendarLink,
    fresh: CalendarPreview?,
    account: CalendarAccount?,
    actions: CalendarActions,
    busy: Boolean,
) {
    val hold = link.hold
    val message = hold?.message?.takeIf { it.isNotBlank() }
    Banner(
        message?.let { stringResource(R.string.todos_cal_held_title, it) } ?: stringResource(R.string.todos_cal_held),
        error = true,
    )
    hold?.let { holdNextWords(it.reason) }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    val plan = fresh ?: hold?.preview
    if (plan != null) PreviewBody(plan, held = true, scope = link.id, withLeftAlone = false)
    if (hold?.reason == "principal_changed" && account != null) {
        Button(onClick = { actions.onNewPassword(account) }, modifier = Modifier.testTag(CalendarTags.NEW_PASSWORD)) {
            Text(stringResource(R.string.todos_cal_update_password))
        }
    }
    if (!CalendarRows.resolvable(hold?.reason)) {
        plan?.let { PreviewLeftAlone(it, link.id, held = true) }
        return
    }
    appliedKindsWords(plan)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    Button(
        onClick = { actions.onSettle(link, false) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.keepTodos(link.id)),
    ) { Text(stringResource(R.string.todos_cal_keep_todos)) }
    OutlinedButton(
        onClick = { actions.onSettle(link, true) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.apply(link.id)),
    ) { Text(applyLabel(plan)) }
    Text(
        stringResource(R.string.todos_cal_keep_todos_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    plan?.let { PreviewLeftAlone(it, link.id, held = true) }
}

/** What "Apply it" does to the person's todos, in the words of its effect and with the count where the button is. */
@Composable
private fun applyLabel(plan: CalendarPreview?): String =
    when (val apply = CalendarRows.applyOf(plan)) {
        CalendarRows.Apply.Stopped -> stringResource(R.string.todos_cal_apply_stopped)
        is CalendarRows.Apply.TakeDayOff ->
            pluralStringResource(R.plurals.todos_cal_apply_day_off, apply.todos, apply.todos)
        is CalendarRows.Apply.Delete -> pluralStringResource(R.plurals.todos_cal_apply_delete, apply.todos, apply.todos)
        is CalendarRows.Apply.Change -> pluralStringResource(R.plurals.todos_cal_apply_change, apply.todos, apply.todos)
    }

/** Each number carries its noun: a bare count reads as something else. */
@Composable
private fun Counts(link: CalendarLink) {
    val c = link.counts
    val parts =
        buildList {
            add(pluralStringResource(R.plurals.todos_cal_count_synced, c.synced, c.synced))
            if (c.held > 0) add(pluralStringResource(R.plurals.todos_cal_count_held, c.held, c.held))
            if (c.leftAlone > 0) add(pluralStringResource(R.plurals.todos_cal_count_left, c.leftAlone, c.leftAlone))
            if (c.frozen > 0) add(pluralStringResource(R.plurals.todos_cal_count_frozen, c.frozen, c.frozen))
        }
    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun HeldPairs(link: CalendarLink) {
    if (link.heldPairs.isEmpty()) return
    var open by rememberSaveable(link.id, "held") { mutableStateOf(true) }
    Fold(pluralStringResource(R.plurals.todos_cal_held_heading, link.heldPairs.size, link.heldPairs.size), open) {
        open = !open
    }
    if (!open) return
    Text(
        stringResource(R.string.todos_cal_held_note),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(start = 8.dp),
    )
    link.heldPairs.forEach {
        Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                it.title.ifBlank { stringResource(R.string.todos_cal_untitled) },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(heldReasonWords(it.reason), style = MaterialTheme.typography.bodySmall)
            if (it.lift.isNotBlank()) {
                Text(
                    it.lift,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Activity(
    link: CalendarLink,
    lines: List<CalendarActivityLine>?,
    zone: ZoneId,
    reveal: Boolean,
    actions: CalendarActions,
) {
    var open by rememberSaveable(link.id, "activity") { mutableStateOf(false) }
    var all by rememberSaveable(link.id, "activity-all") { mutableStateOf(false) }
    val today = remember { LocalDate.now(zone) }
    LaunchedEffect(reveal) {
        if (reveal) {
            open = true
            actions.onRevealed()
        }
    }
    LaunchedEffect(open, link.lastPassAt) { if (open) actions.onLoadActivity(link) }
    Fold(stringResource(R.string.todos_cal_activity), open) { open = !open }
    if (!open) return
    if (lines.isNullOrEmpty()) {
        Text(
            stringResource(R.string.todos_cal_activity_none),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
    // What can be taken back comes first: those are the lines a person opens this list for.
    val ordered = CalendarRows.activityOrder(lines.orEmpty())
    val shown = ordered.let { if (all) it else it.take(FOLDED_LINES) }
    shown.forEach { line ->
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(line.text, style = MaterialTheme.typography.bodyMedium)
                CalendarRows.timeWords(line.at, zone, today)?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (line.changeId != null && line.undone) {
                Text(
                    stringResource(R.string.todos_cal_undone),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp).testTag(CalendarTags.undone(line.id)),
                )
            } else if (line.changeId != null) {
                TextButton(
                    onClick = { actions.onUndoLine(link, line) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(CalendarTags.undoLine(line.id)),
                ) { Text(stringResource(R.string.todos_undo)) }
            }
        }
    }
    val total = lines?.size ?: 0
    if (total > FOLDED_LINES) {
        TextButton(onClick = { all = !all }, modifier = Modifier.testTag(CalendarTags.SHOW_ALL)) {
            Text(
                if (all) {
                    stringResource(
                        R.string.todos_cal_show_fewer,
                    )
                } else {
                    stringResource(R.string.todos_cal_show_all, total)
                },
            )
        }
    }
}

@Composable
private fun LinkActions(
    link: CalendarLink,
    account: CalendarAccount?,
    busy: Boolean,
    actions: CalendarActions,
) {
    val running = link.state == CalendarLinkState.Active || link.state == CalendarLinkState.Paused
    if (running) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (link.state == CalendarLinkState.Active) {
                Button(
                    onClick = { actions.onSync(link) },
                    enabled = !busy,
                    modifier = Modifier.testTag(CalendarTags.sync(link.id)),
                ) { Text(stringResource(if (busy) R.string.todos_cal_syncing else R.string.todos_cal_sync_now)) }
            }
            val paused = link.state == CalendarLinkState.Paused
            OutlinedButton(
                onClick = { actions.onPause(link, !paused) },
                enabled = !busy,
                modifier = Modifier.testTag(CalendarTags.pause(link.id)),
            ) { Text(stringResource(if (paused) R.string.todos_cal_resume else R.string.todos_cal_pause)) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (link.state != CalendarLinkState.Preview && link.state != CalendarLinkState.Closing) {
            TextButton(onClick = { actions.onUndoSince(link) }, enabled = !busy) {
                Text(stringResource(R.string.todos_cal_undo_since))
            }
        }
        // A refused sign-in is one failed check among others: the new password is offered as soon as one failed
        // (an account already known to be refused has its own button).
        if (account != null &&
            account.state.raw != "sign_in_refused" &&
            CalendarRows.failing(link) &&
            link.state == CalendarLinkState.Active
        ) {
            TextButton(
                onClick = { actions.onNewPassword(account) },
                modifier = Modifier.testTag(CalendarTags.CARD_PASSWORD),
            ) { Text(stringResource(R.string.todos_cal_update_password)) }
        }
    }
}

/** Disconnect stands alone at the end of the card, away from the two buttons used every day. */
@Composable
private fun DisconnectButton(
    link: CalendarLink,
    busy: Boolean,
    actions: CalendarActions,
) {
    TextButton(
        onClick = { actions.onDisconnect(link) },
        enabled = !busy && link.state != CalendarLinkState.Closing,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.testTag(CalendarTags.disconnect(link.id)),
    ) { Text(stringResource(R.string.todos_cal_disconnect)) }
}

/** The failure of the last press on a card or account, with its dismissal. */
@Composable
private fun Failure(
    id: String,
    failure: CalendarFailure,
    actions: CalendarActions,
) {
    Row(
        Modifier.fillMaxWidth().testTag(CalendarTags.ERROR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            failureWords(failure),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { actions.onDismissFailure(id) }) { Text(stringResource(R.string.todos_close)) }
    }
}

@Composable
internal fun Banner(
    text: String,
    error: Boolean,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
    )
}

/** A heading that unfolds what is under it: a full-width row with its chevron at the right edge, announced as expanded or collapsed. */
@Composable
internal fun Fold(
    text: String,
    open: Boolean,
    onToggle: () -> Unit,
) {
    val state = stringResource(if (open) R.string.todos_cal_fold_open else R.string.todos_cal_fold_closed)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Icon(
            if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val FOLDED_LINES = 5
