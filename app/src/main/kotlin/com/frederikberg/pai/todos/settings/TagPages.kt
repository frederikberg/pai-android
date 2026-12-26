package com.frederikberg.pai.todos.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.kit.todos.ListRules
import com.frederikberg.pai.kit.todos.TagColors
import com.frederikberg.pai.kit.todos.TodoColor
import com.frederikberg.pai.kit.todos.deleteTag
import com.frederikberg.pai.kit.todos.mergeTag
import com.frederikberg.pai.kit.todos.renameTag
import com.frederikberg.pai.kit.todos.updateTag
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.onPage
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.isLargeText
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

@Composable
internal fun TagsPage(
    at: Arranging,
    nav: AppNavigator,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val all =
        at.me
            ?.tags
            .orEmpty()
            .sortedBy { it.name.lowercase() }
    val found = all.filter { it.name.contains(typed.trim().trimStart('#'), ignoreCase = true) }
    val (used, unused) = found.partition { it.openCount > 0 }
    ArrangePage(stringResource(R.string.todos_tags), nav::back, ready = at.me != null, retry = at.retry) {
        if (all.isEmpty()) {
            EmptyState(
                PaiIcons.sell,
                stringResource(R.string.todos_tags_empty),
                stringResource(R.string.todos_tags_empty_text),
            )
            return@ArrangePage
        }
        if (all.size > FEW) {
            PaiField(typed, { typed = it }, stringResource(R.string.todos_tags_find), leadingIcon = PaiIcons.search)
        }
        if (used.isNotEmpty()) {
            SectionLabel(stringResource(R.string.todos_tags_used), inset = 4.dp)
            Tags(at, used) { nav.open(Route.TodosSettings("tags/${it.id}")) }
        }
        if (unused.isNotEmpty()) {
            SectionLabel(stringResource(R.string.todos_tags_unused), inset = 4.dp)
            Tags(at, unused) { nav.open(Route.TodosSettings("tags/${it.id}")) }
        }
        if (found.isEmpty()) Explained(stringResource(R.string.todos_tags_none))
    }
}

/** So few tags are seen at a glance. */
private const val FEW = 8

@Composable
private fun Tags(
    at: Arranging,
    tags: List<TodoTag>,
    onOpen: (TodoTag) -> Unit,
) = PaiGroup {
    val colors = remember(at.me) { TagColors(at.me?.tags.orEmpty()) }
    val lists =
        at.me
            ?.lists
            .orEmpty()
            .associateBy { it.id }
    tags.forEach { tag ->
        val list = lists[tag.listId]
        val may = ListRules.editsTags(list)
        val open = pluralStringResource(R.plurals.todos_open, tag.openCount, tag.openCount)
        // In large text a count beside the name would squeeze it, so it goes under it.
        val below = isLargeText()
        PaiRow(
            tag.name,
            Modifier.testTag(TodosTags.settings(tag.id)),
            leading = { PaiIcon(PaiIcons.sell, null, tint = colors.of(tag.name).onPage) },
            second =
                listOfNotNull(
                    open.takeIf { below },
                    // Its list tells two tags of one name apart, and says whose tag it is.
                    list?.takeIf { it.kind != "personal" || lists.size > 1 }?.name,
                    stringResource(R.string.todos_quiet).takeIf { tag.quiet },
                ).joinToString(" · ").ifEmpty { null },
            value = open.takeUnless { below },
            opens = if (may) RowOpens.Place else RowOpens.Nothing,
            onClick = if (may) ({ onOpen(tag) }) else null,
        )
    }
}

/** One tag: its name and colour, giving its todos another one instead, and deleting it. */
@Composable
internal fun TagPage(
    at: Arranging,
    id: String,
    nav: AppNavigator,
) {
    val tags = at.me?.tags.orEmpty()
    val tag = tags.firstOrNull { it.id == id }
    val list = at.me?.lists?.firstOrNull { it.id == tag?.listId }
    var coloring by rememberSaveable { mutableStateOf(false) }
    var merging by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current
    val colors = remember(tags) { TagColors(tags) }
    val siblings = tags.filter { it.listId == tag?.listId && it.id != id }.sortedBy { it.name.lowercase() }
    ArrangePage(tag?.name ?: stringResource(R.string.todos_tag), nav::back, ready = at.me != null, retry = at.retry) {
        if (tag == null) {
            Explained(stringResource(R.string.todos_tag_gone))
            return@ArrangePage
        }
        NameField(tag.id, tag.name, stringResource(R.string.todos_tag)) { at.store.renameTag(tag, it) }
        val others = list?.let { ListRules.others(it, at.me) }.orEmpty()
        if (list != null && others.isNotEmpty()) {
            Explained(stringResource(R.string.todos_tag_shared, list.name, others.joinToString { it.displayName }))
        }
        PaiGroup(Modifier.padding(top = 12.dp)) {
            ColorRow(colors.of(tag.name)) { coloring = true }
            PaiSwitchRow(
                stringResource(R.string.todos_quiet),
                tag.quiet,
                { at.store.updateTag(tag, "quiet" to JsonPrimitive(it)) },
                leading = { PaiIcon(PaiIcons.playlistRemove, null) },
                second = stringResource(R.string.todos_quiet_text),
            )
            if (siblings.isNotEmpty()) {
                PaiRow(
                    stringResource(R.string.todos_merge),
                    Modifier.testTag(TodosTags.MERGE),
                    leading = { PaiIcon(PaiIcons.callMerge, null) },
                    second = stringResource(R.string.todos_merge_text),
                    secondLines = 3,
                    opens = RowOpens.Place,
                    onClick = { merging = true },
                )
            }
        }
        PaiButton(
            stringResource(R.string.todos_tag_delete),
            {
                nav.back()
                at.said(resources.getString(R.string.todos_tag_deleted, tag.name), at.store.deleteTag(tag))
            },
            Modifier.fillMaxWidth().padding(top = 20.dp).testTag(TodosTags.DELETE),
            style = PaiButtonStyle.Danger,
        )
        Explained(pluralStringResource(R.plurals.todos_tag_delete_text, tag.openCount, tag.openCount))
    }
    if (tag == null) return
    if (coloring) {
        ColorSheet(TodoColor.stored(tag.color), stringResource(R.string.todos_colour_auto_tag), {
            at.store.updateTag(tag, "color" to (it?.key?.let(::JsonPrimitive) ?: JsonNull))
        }) { coloring = false }
    }
    if (merging) {
        PaiSheet({ merging = false }, title = stringResource(R.string.todos_merge_title, tag.name)) { sheet ->
            Column(Modifier.sheetMargin()) {
                Explained(pluralStringResource(R.plurals.todos_merge_ask, tag.openCount, tag.openCount, tag.name))
                PaiGroup {
                    siblings.forEach { other ->
                        PaiRow(
                            other.name,
                            Modifier.testTag(TodosTags.settings("into-${other.name}")),
                            leading = { PaiIcon(PaiIcons.sell, null, tint = colors.of(other.name).onPage) },
                            onClick = {
                                sheet.close {
                                    merging = false
                                    nav.back()
                                    at.said(
                                        resources.getString(R.string.todos_merged, tag.name, other.name),
                                        at.store.mergeTag(tag, other),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
