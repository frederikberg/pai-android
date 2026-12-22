package com.frederikberg.pai.todos.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarAccount
import com.frederikberg.pai.contract.CalendarActivityLine
import com.frederikberg.pai.contract.CalendarLink
import com.frederikberg.pai.contract.CalendarLinkState
import com.frederikberg.pai.kit.todos.CalendarFailure
import com.frederikberg.pai.kit.todos.CalendarRows
import com.frederikberg.pai.kit.todos.CalendarState
import com.frederikberg.pai.todos.TodosTopBar
import java.time.Instant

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

    fun link(id: String) = "todos-calendar-link-$id"

    fun sync(id: String) = "todos-calendar-sync-$id"

    fun pause(id: String) = "todos-calendar-pause-$id"

    fun disconnect(id: String) = "todos-calendar-disconnect-$id"

    fun apply(id: String) = "todos-calendar-apply-$id"

    fun keepTodos(id: String) = "todos-calendar-keep-$id"

    fun undoLine(id: String) = "todos-calendar-undo-line-$id"

    fun makeTodo(uid: String) = "todos-calendar-make-todo-$uid"

    fun calendar(url: String) = "todos-calendar-choice-$url"
}

/** What a press in the Calendar section does; the route wires each to the store. */
class CalendarActions(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onConnect: () -> Unit,
    val onResume: (CalendarLink) -> Unit,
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
                LazyColumn(
                    Modifier.fillMaxSize().padding(padding).testTag(CalendarTags.SCREEN),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (overview.links.isEmpty()) {
                        item(key = "empty") { EmptyState(actions.onConnect) }
                    }
                    items(overview.accounts.filter { it.id !in usedAccounts }, key = { "a-${it.id}" }) {
                        UnusedAccount(it, state, actions)
                    }
                    items(overview.links, key = { "l-${it.id}" }) { link ->
                        val account = overview.accounts.firstOrNull { it.id == link.accountId }
                        LinkCard(link, account, listNames[link.listId], state, now, actions)
                    }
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
        Text(
            stringResource(R.string.todos_cal_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onConnect, modifier = Modifier.testTag(CalendarTags.CONNECT)) {
            Text(stringResource(R.string.todos_cal_connect))
        }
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
            Text(account.label.ifBlank { account.serverUrl }, style = MaterialTheme.typography.titleMedium)
            Text(account.username, style = MaterialTheme.typography.bodySmall)
            AccountProblem(account, actions)
            state.failures[account.id]?.let { Failure(account.id, it, actions) }
            TextButton(onClick = { actions.onRemoveAccount(account) }, enabled = account.id !in state.busy) {
                Text(stringResource(R.string.todos_cal_remove_account))
            }
        }
    }
}

@Composable
private fun AccountProblem(
    account: CalendarAccount,
    actions: CalendarActions,
) {
    if (account.state.isOk) return
    val words =
        when (account.state.raw) {
            "sign_in_refused" -> stringResource(R.string.todos_cal_account_sign_in)
            "unreachable" -> stringResource(R.string.todos_cal_account_unreachable)
            else -> stringResource(R.string.todos_cal_account_refused, account.lastError.orEmpty())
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
    actions: CalendarActions,
) {
    val busy = link.id in state.busy
    Card(
        Modifier.fillMaxWidth().testTag(CalendarTags.link(link.id)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(link.calendarName, style = MaterialTheme.typography.titleMedium)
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
                    stringResource(R.string.todos_cal_account_line, it.username, it.label.ifBlank { it.serverUrl }),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AccountProblem(it, actions)
            }
            Standing(link, now, actions, busy)
            state.failures[link.id]?.let { Failure(link.id, it, actions) }
            if (link.state != CalendarLinkState.Preview) {
                Counts(link)
                HeldPairs(link)
                LeftAlone(link, busy, actions)
                Activity(link, state.activity[link.id], actions)
            }
            LinkActions(link, busy, actions)
        }
    }
}

/** What the link is doing now, and for a stopped one why and what the person can do. */
@Composable
private fun Standing(
    link: CalendarLink,
    now: Instant,
    actions: CalendarActions,
    busy: Boolean,
) {
    when (link.state) {
        CalendarLinkState.Active -> {
            val ago = CalendarRows.checkedAgo(link, now)
            Text(
                if (ago != null) {
                    stringResource(R.string.todos_cal_in_step, ago)
                } else {
                    stringResource(R.string.todos_cal_never_checked)
                },
            )
            if (CalendarRows.failing(
                    link,
                )
            ) {
                Banner(stringResource(R.string.todos_cal_check_failed, link.lastError.orEmpty()), true)
            }
            if (link.counts.waiting > 0) {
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
        CalendarLinkState.Held -> Held(link, actions, busy)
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

/** A stopped link: the server's sentence, and for a guard the stopped plan with the three ways out. */
@Composable
private fun Held(
    link: CalendarLink,
    actions: CalendarActions,
    busy: Boolean,
) {
    val hold = link.hold
    Banner(hold?.message?.takeIf { it.isNotBlank() } ?: stringResource(R.string.todos_cal_held), error = true)
    val plan = hold?.preview ?: return
    Text(
        stringResource(R.string.todos_cal_plan, plan.creates, plan.updates, plan.removes, plan.effectsTotal),
        style = MaterialTheme.typography.bodyMedium,
    )
    plan.effects.take(PLAN_EFFECTS_SHOWN).forEach {
        Text("${effectKindWords(it.kind)}: ${it.title}", style = MaterialTheme.typography.bodySmall)
    }
    Button(
        onClick = { actions.onSettle(link, true) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.apply(link.id)),
    ) { Text(stringResource(R.string.todos_cal_apply)) }
    OutlinedButton(
        onClick = { actions.onSettle(link, false) },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().testTag(CalendarTags.keepTodos(link.id)),
    ) { Text(stringResource(R.string.todos_cal_keep_todos)) }
    Text(
        stringResource(R.string.todos_cal_keep_todos_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
        }
    Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun HeldPairs(link: CalendarLink) {
    if (link.heldPairs.isEmpty()) return
    var open by rememberSaveable(link.id, "held") { mutableStateOf(true) }
    Fold(pluralStringResource(R.plurals.todos_cal_held_heading, link.heldPairs.size, link.heldPairs.size), open) {
        open =
            !open
    }
    if (open) {
        link.heldPairs.forEach {
            Column(Modifier.padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(it.title.ifBlank { it.uid }, style = MaterialTheme.typography.bodyMedium)
                Text(
                    it.lift.ifBlank { leftAloneWords(it.reason) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LeftAlone(
    link: CalendarLink,
    busy: Boolean,
    actions: CalendarActions,
) {
    link.leftAlone.filter { it.count > 0 }.forEach { group ->
        var open by rememberSaveable(link.id, group.reason) { mutableStateOf(false) }
        Fold(stringResource(R.string.todos_cal_left_group, leftAloneWords(group.reason), group.count), open) {
            open =
                !open
        }
        if (open) {
            group.items.forEach { item ->
                Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(item.title.ifBlank { item.uid }, style = MaterialTheme.typography.bodyMedium)
                        item.day?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                    TextButton(
                        onClick = { actions.onMakeTodo(link, item.uid) },
                        enabled = !busy,
                        modifier = Modifier.testTag(CalendarTags.makeTodo(item.uid)),
                    ) { Text(stringResource(R.string.todos_cal_make_todo)) }
                }
            }
            if (group.count > group.items.size) {
                Text(
                    stringResource(R.string.todos_cal_more, group.count - group.items.size),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Activity(
    link: CalendarLink,
    lines: List<CalendarActivityLine>?,
    actions: CalendarActions,
) {
    var open by rememberSaveable(link.id, "activity") { mutableStateOf(false) }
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
    lines.orEmpty().forEach { line ->
        Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(line.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (line.changeId != null) {
                TextButton(
                    onClick = { actions.onUndoLine(link, line) },
                    modifier = Modifier.testTag(CalendarTags.undoLine(line.id)),
                ) { Text(stringResource(R.string.todos_undo)) }
            }
        }
    }
}

@Composable
private fun LinkActions(
    link: CalendarLink,
    busy: Boolean,
    actions: CalendarActions,
) {
    val running = link.state == CalendarLinkState.Active || link.state == CalendarLinkState.Paused
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (link.state == CalendarLinkState.Active) {
            TextButton(
                onClick = { actions.onSync(link) },
                enabled = !busy,
                modifier = Modifier.testTag(CalendarTags.sync(link.id)),
            ) { Text(stringResource(if (busy) R.string.todos_cal_syncing else R.string.todos_cal_sync_now)) }
        }
        if (running) {
            val paused = link.state == CalendarLinkState.Paused
            TextButton(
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
        TextButton(
            onClick = { actions.onDisconnect(link) },
            enabled = !busy && link.state != CalendarLinkState.Closing,
            modifier = Modifier.testTag(CalendarTags.disconnect(link.id)),
        ) { Text(stringResource(R.string.todos_cal_disconnect)) }
    }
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

/** A heading that unfolds what is under it. */
@Composable
private fun Fold(
    text: String,
    open: Boolean,
    onToggle: () -> Unit,
) {
    TextButton(onClick = onToggle) {
        Text((if (open) "\u25BE " else "\u25B8 ") + text, style = MaterialTheme.typography.labelLarge)
    }
}

private const val PLAN_EFFECTS_SHOWN = 8
