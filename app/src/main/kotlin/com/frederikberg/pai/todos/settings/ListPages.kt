package com.frederikberg.pai.todos.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoMember
import com.frederikberg.pai.contract.TodoPerson
import com.frederikberg.pai.kit.todos.ListRules
import com.frederikberg.pai.kit.todos.Settled
import com.frederikberg.pai.kit.todos.TodoColor
import com.frederikberg.pai.kit.todos.TodoLook
import com.frederikberg.pai.kit.todos.archiveList
import com.frederikberg.pai.kit.todos.createList
import com.frederikberg.pai.kit.todos.removeMember
import com.frederikberg.pai.kit.todos.renameList
import com.frederikberg.pai.kit.todos.setRole
import com.frederikberg.pai.kit.todos.share
import com.frederikberg.pai.kit.todos.updateList
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.todos.todoIcon
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiDialog
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

@Composable
internal fun ListsPage(
    at: Arranging,
    nav: AppNavigator,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    val new = stringResource(R.string.todos_new_list)
    ArrangePage(
        stringResource(R.string.todos_lists),
        nav::back,
        ready = at.me != null,
        retry = at.retry,
        actions = { PaiIconButton(PaiIcons.add, new, { naming = true }) },
    ) {
        PaiGroup {
            at.me?.lists.orEmpty().filterNot { it.archived }.forEach { list ->
                val look = TodoLook.of(list)
                val others = ListRules.others(list, at.me)
                PaiRow(
                    list.name,
                    titleStyle = PaiType.row.written,
                    modifier = Modifier.testTag(TodosTags.settings(list.id)),
                    leading = { PaiIcon(todoIcon(look.icon), null, tint = look.color.onPage) },
                    titleIcon = if (list.locked) PaiIcons.lock else null,
                    second =
                        if (others.isEmpty()) {
                            stringResource(R.string.todos_only_you)
                        } else {
                            stringResource(R.string.todos_with, others.joinToString { it.displayName })
                        },
                    opens = RowOpens.Place,
                    onClick = { nav.open(Route.TodosSettings("lists/${list.id}")) },
                )
            }
            PaiRow(
                new,
                Modifier.testTag(TodosTags.NEW_LIST),
                leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
                titleStyle = PaiType.row.copy(color = PaiColors.current.accentText),
                onClick = { naming = true },
            )
        }
    }
    if (naming) {
        NewNameSheet(
            new,
            stringResource(R.string.todos_new_list_hint),
            stringResource(R.string.todos_new_list_text),
            stringResource(R.string.todos_new_list_make),
            { nav.open(Route.TodosSettings("lists/${at.store.createList(it)}")) },
        ) { naming = false }
    }
}

private enum class ListAsk { Color, Icon, Archive, Leave }

/** One list: its name and look, who is on it, and leaving it or putting it away. */
@Composable
internal fun ListPage(
    at: Arranging,
    id: String,
    nav: AppNavigator,
) {
    val list = at.me?.lists?.firstOrNull { it.id == id && !it.archived }
    var asking by rememberSaveable { mutableStateOf<ListAsk?>(null) }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    val resources = LocalResources.current
    ArrangePage(list?.name ?: stringResource(R.string.todos_list), nav::back, ready = at.me != null, retry = at.retry) {
        if (list == null) {
            Explained(stringResource(R.string.todos_list_gone))
            return@ArrangePage
        }
        val others = ListRules.others(list, at.me)
        if (ListRules.manages(list)) {
            NameField(
                list.id,
                list.name,
                stringResource(R.string.todos_new_list_hint),
            ) { at.store.renameList(list, it) }
            if (others.isNotEmpty()) Explained(stringResource(R.string.todos_list_for_all, names(others)))
        } else {
            Explained(readOnly(list, others))
        }
        if (ListRules.styles(list)) {
            PaiGroup(Modifier.padding(top = 12.dp)) {
                LookRows(TodoLook.of(list), { asking = ListAsk.Color }, { asking = ListAsk.Icon })
            }
        }
        if (list.kind != "personal") {
            SectionLabel(stringResource(R.string.todos_people), inset = 4.dp)
            PaiGroup {
                list.members.forEach { member ->
                    val may = ListRules.manages(list) && !ListRules.isLastOwner(list, member)
                    val self = member.principal == at.me.principal
                    PaiRow(
                        if (self) stringResource(R.string.todos_you, member.displayName) else member.displayName,
                        Modifier.testTag(TodosTags.settings(member.principal)),
                        leading = { PaiIcon(PaiIcons.person, null, tint = PaiColors.current.on2) },
                        second =
                            stringResource(R.string.todos_their_agents).takeIf { member.principal.startsWith("ns:") },
                        value = roleName(member.role),
                        opens = if (may && !self) RowOpens.Place else RowOpens.Nothing,
                        onClick = if (may && !self) ({ person = member.principal }) else null,
                    )
                }
                if (ListRules.manages(list)) {
                    PaiRow(
                        stringResource(R.string.todos_add_person),
                        Modifier.testTag(TodosTags.ADD_PERSON),
                        leading = { PaiIcon(PaiIcons.add, null, tint = PaiColors.current.accentText) },
                        titleStyle = PaiType.row.copy(color = PaiColors.current.accentText),
                        onClick = { nav.open(Route.TodosSettings("lists/${list.id}/share")) },
                    )
                }
            }
        }
        if (list.kind != "shared" || list.role != "owner") return@ArrangePage
        PaiGroup(Modifier.padding(top = 20.dp)) {
            PaiSwitchRow(
                stringResource(R.string.todos_lock),
                list.locked,
                { at.store.updateList(list, "locked" to JsonPrimitive(it)) },
                second =
                    stringResource(if (others.isEmpty()) R.string.todos_lock_text else R.string.todos_lock_text_shared),
            )
        }
        if (list.locked) return@ArrangePage
        val canLeave = ListRules.owners(list).size > 1
        if (canLeave) {
            PaiButton(
                stringResource(R.string.todos_leave),
                { asking = ListAsk.Leave },
                Modifier.fillMaxWidth().padding(top = 20.dp).testTag(TodosTags.LEAVE),
                style = PaiButtonStyle.Soft,
            )
        }
        PaiButton(
            stringResource(R.string.todos_archive),
            { asking = ListAsk.Archive },
            Modifier.fillMaxWidth().padding(top = if (canLeave) 12.dp else 20.dp).testTag(TodosTags.ARCHIVE),
            style = PaiButtonStyle.Danger,
        )
        Explained(
            if (!canLeave && others.isNotEmpty()) {
                stringResource(R.string.todos_leave_not, others.joinToString { it.displayName })
            } else {
                stringResource(R.string.todos_archive_text)
            },
        )
    }
    if (list == null) return
    val others = ListRules.others(list, at.me)
    val close = { asking = null }
    when (asking) {
        ListAsk.Color ->
            ColorSheet(TodoColor.stored(list.color), stringResource(R.string.todos_colour_auto), {
                at.store.updateList(list, "color" to (it?.key?.let(::JsonPrimitive) ?: JsonNull))
            }, close)
        ListAsk.Icon ->
            IconSheet(list.icon, TodoLook.of(list).color, stringResource(R.string.todos_symbol_auto), {
                at.store.updateList(list, "icon" to (it?.let(::JsonPrimitive) ?: JsonNull))
            }, close)
        ListAsk.Archive -> {
            val open = pluralStringResource(R.plurals.todos_open_todos, list.counts.open, list.counts.open)
            PaiDialog(
                stringResource(R.string.todos_archive_title, list.name),
                if (others.isEmpty()) {
                    stringResource(R.string.todos_archive_ask, open)
                } else {
                    stringResource(R.string.todos_archive_ask_shared, open, names(others))
                },
                stringResource(R.string.todos_archive_do),
                stringResource(R.string.todos_cancel),
                {
                    close()
                    at.said(resources.getString(R.string.todos_archived, list.name), at.store.archiveList(list))
                    nav.back()
                },
                close,
                confirmModifier = Modifier.testTag(TodosTags.CONFIRM),
            )
        }
        ListAsk.Leave ->
            PaiDialog(
                stringResource(R.string.todos_leave_title, list.name),
                stringResource(R.string.todos_leave_ask, names(others), owners(list, at)),
                stringResource(R.string.todos_leave_do),
                stringResource(R.string.todos_cancel),
                {
                    close()
                    list.members.firstOrNull { it.principal == at.me.principal }?.let {
                        at.store.removeMember(
                            list,
                            it,
                        )
                    }
                    nav.back()
                },
                close,
                confirmModifier = Modifier.testTag(TodosTags.CONFIRM),
            )
        null -> Unit
    }
    list.members.firstOrNull { it.principal == person }?.let { member ->
        PersonSheet(at, list, member) { person = null }
    }
}

@Composable
private fun names(people: List<TodoMember>): String =
    when (people.size) {
        1 -> people.first().displayName
        else ->
            stringResource(
                R.string.todos_and,
                people.dropLast(1).joinToString { it.displayName },
                people.last().displayName,
            )
    }

/** The owners who stay when this person leaves. */
@Composable
private fun owners(
    list: TodoList,
    at: Arranging,
) = names(ListRules.owners(list).filter { it.principal != at.me?.principal })

@Composable
private fun readOnly(
    list: TodoList,
    others: List<TodoMember>,
): String {
    val owners = ListRules.owners(list)
    return when {
        list.kind == "personal" -> stringResource(R.string.todos_list_personal)
        list.locked && list.role == "owner" -> stringResource(R.string.todos_list_locked)
        list.kind == "issues" || owners.isEmpty() || others.isEmpty() -> stringResource(R.string.todos_list_fixed)
        else -> stringResource(R.string.todos_list_theirs, names(owners))
    }
}

@Composable
private fun roleName(role: String) =
    when (role) {
        "owner" -> stringResource(R.string.todos_role_owner)
        "editor" -> stringResource(R.string.todos_role_editor)
        "filer" -> stringResource(R.string.todos_role_filer)
        "viewer" -> stringResource(R.string.todos_role_viewer)
        else -> role
    }

@Composable
private fun roleHint(role: String) =
    stringResource(
        when (role) {
            "owner" -> R.string.todos_role_owner_text
            "filer" -> R.string.todos_role_filer_text
            "viewer" -> R.string.todos_role_viewer_text
            else -> R.string.todos_role_editor_text
        },
    )

@Composable
private fun Roles(
    chosen: String,
    onPick: (String) -> Unit,
) = PaiGroup {
    ListRules.ROLES.forEach { role ->
        PaiRow(
            roleName(role),
            Modifier.testTag(TodosTags.settings("role-$role")),
            second = roleHint(role),
            secondLines = 4,
            trailing = { PaiRadio(role == chosen) },
            onClick = { onPick(role) },
        )
    }
}

/** What someone may do on a list, and taking them off it. */
@Composable
private fun PersonSheet(
    at: Arranging,
    list: TodoList,
    member: TodoMember,
    onClose: () -> Unit,
) {
    var removing by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current
    if (removing) {
        PaiDialog(
            stringResource(R.string.todos_remove_title, member.displayName),
            stringResource(R.string.todos_remove_ask, member.displayName, list.name),
            stringResource(R.string.todos_remove_do),
            stringResource(R.string.todos_cancel),
            {
                onClose()
                at.said(
                    resources.getString(R.string.todos_removed, member.displayName, list.name),
                    at.store.removeMember(list, member),
                )
            },
            onClose,
            confirmModifier = Modifier.testTag(TodosTags.CONFIRM),
        )
        return
    }
    PaiSheet(
        onClose,
        title = member.displayName,
        subtitle = list.name,
        subtitleStyle = PaiType.body2.written,
    ) { sheet ->
        Column(Modifier.sheetMargin()) {
            Roles(member.role) { role ->
                sheet.close {
                    if (role != member.role) {
                        at.said(
                            resources.getString(R.string.todos_role_changed, member.displayName),
                            at.store.setRole(list, member, role),
                        )
                    }
                    onClose()
                }
            }
            PaiButton(
                stringResource(R.string.todos_remove),
                { removing = true },
                Modifier.fillMaxWidth().padding(vertical = 16.dp).testTag(TodosTags.REMOVE),
                style = PaiButtonStyle.Danger,
            )
        }
    }
}

/**
 * Letting someone onto a list: who, what they may do, and a button that names both. A list shown to the wrong person
 * cannot be unseen, so a tap on a name alone shares nothing.
 */
@Composable
internal fun SharePage(
    at: Arranging,
    id: String,
    nav: AppNavigator,
) {
    val list = at.me?.lists?.firstOrNull { it.id == id }
    var people by remember { mutableStateOf<List<TodoPerson>?>(null) }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var role by rememberSaveable { mutableStateOf("editor") }
    var busy by remember { mutableStateOf(false) }
    var refusal by rememberSaveable { mutableStateOf<String?>(null) }
    val mail = rememberTextFieldState()
    val typed = mail.text.toString().trim()
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    LaunchedEffect(at.browse) { people = at.browse.people() }
    val open =
        people
            .orEmpty()
            .filter { p -> list?.members.orEmpty().none { it.principal == p.principal } }
            .sortedBy { it.displayName.lowercase() }
    val person = open.firstOrNull { it.principal == chosen }
    val who = person?.displayName ?: typed.takeIf { ListRules.looksLikeEmail(it) }

    fun share() {
        if (list == null || who == null || busy) return
        busy = true
        refusal = null
        val change =
            at.store.share(list, role, user = person?.userId, email = typed.takeIf { person == null })
        scope.launch {
            when (val how = at.store.settle(change)) {
                is Settled.Refused -> {
                    // Said under the field, with everything still there to correct.
                    at.store.noticeShown()
                    refusal = how.words
                }
                else -> {
                    at.said(resources.getString(R.string.todos_shared, list.name, who), change)
                    withContext(Dispatchers.Main) { nav.back() }
                }
            }
            busy = false
        }
    }
    ArrangePage(
        stringResource(R.string.todos_add_person),
        nav::back,
        ready = at.me != null,
        retry = at.retry,
        bottomBar = {
            PaiButton(
                if (who == null) {
                    stringResource(R.string.todos_share)
                } else {
                    stringResource(R.string.todos_share_with, who)
                },
                ::share,
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).testTag(TodosTags.SHARE),
                enabled = who != null && !busy && list != null,
            )
        },
    ) {
        if (list == null) {
            Explained(stringResource(R.string.todos_list_gone))
            return@ArrangePage
        }
        if (open.isNotEmpty()) {
            SectionLabel(stringResource(R.string.todos_share_known), inset = 4.dp)
            PaiGroup {
                open.forEach { p ->
                    PaiRow(
                        p.displayName,
                        Modifier.testTag(TodosTags.settings(p.principal)),
                        leading = { PaiIcon(PaiIcons.person, null, tint = PaiColors.current.on2) },
                        trailing = { PaiRadio(p.principal == chosen) },
                        onClick = {
                            chosen = if (chosen == p.principal) null else p.principal
                            refusal = null
                        },
                    )
                }
            }
            SectionLabel(stringResource(R.string.todos_share_or), inset = 4.dp)
        }
        PaiField(
            mail,
            stringResource(R.string.todos_share_mail_hint),
            Modifier.testTag(TodosTags.SHARE_MAIL),
            label = if (open.isEmpty()) stringResource(R.string.todos_share_mail) else null,
            enabled = person == null,
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Email,
                ),
        )
        Explained(stringResource(R.string.todos_share_mail_text))
        refusal?.let {
            NoticeCard(
                it,
                title = stringResource(R.string.todos_share_failed),
                hue = com.frederikberg.pai.ui.theme.PaiHue.Red,
            )
        }
        SectionLabel(stringResource(R.string.todos_share_role), inset = 4.dp)
        Roles(role) { role = it }
        if (who != null) {
            Text(
                stringResource(
                    if (role == "filer") R.string.todos_share_sees_own else R.string.todos_share_sees_all,
                    who,
                    list.name,
                    pluralStringResource(R.plurals.todos_open_todos, list.counts.open, list.counts.open),
                ),
                style = PaiType.body,
                color = PaiColors.current.on,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp),
            )
        }
    }
}
