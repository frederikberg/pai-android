package com.frederikberg.pai.todos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.todos.TodoRows
import com.frederikberg.pai.kit.todos.TodosState

object TodosTags {
    const val BROWSE = "todos-browse"
    const val PAGE = "todos-page"
    const val ADD_FIELD = "todos-add-field"
    const val ADD_SEND = "todos-add-send"
    const val RETRY = "todos-retry"
    const val CALENDAR = "todos-calendar-entry"
    const val SHEET = "todos-sheet"
    const val SUBTASK_FIELD = "todos-subtask-field"
    const val ENCRYPT_NEW = "todos-encrypt-new"
    const val ENCRYPT_ROW = "todos-encrypt-row"
    const val ENCRYPT_SWITCH = "todos-encrypt-switch"
    const val DECRYPT_CONFIRM = "todos-decrypt-confirm"

    fun page(key: String) = "todos-open-$key"

    fun row(id: String) = "todos-row-$id"

    fun tick(id: String) = "todos-tick-$id"
}

/** The person's views and lists, each one tap from its todos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodosBrowseScreen(
    state: TodosState,
    onOpenPage: (String) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onOpenCalendar: () -> Unit = {},
) {
    val me = state.me
    Scaffold(topBar = { TodosTopBar(stringResource(R.string.app_todos), onBack, appHeader = true) }) { padding ->
        when {
            me == null && state.meFailed ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp)
                        .testTag(TodosTags.BROWSE),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stringResource(R.string.todos_load_failed))
                    Button(onClick = onRetry, modifier = Modifier.testTag(TodosTags.RETRY)) {
                        Text(stringResource(R.string.todos_retry))
                    }
                }
            me == null -> Column(Modifier.fillMaxSize().padding(padding).testTag(TodosTags.BROWSE)) {}
            else -> {
                val views = TodoRows.drawableViews(me.views)
                val lists = me.lists.filterNot { it.archived }
                LazyColumn(Modifier.fillMaxSize().padding(padding).testTag(TodosTags.BROWSE)) {
                    if (views.isNotEmpty()) {
                        item(key = "views-heading") { Heading(stringResource(R.string.todos_views)) }
                        items(views, key = { "v-${it.id}" }) {
                            ListItem(
                                headlineContent = { Text(it.name) },
                                modifier =
                                    Modifier
                                        .clickable {
                                            onOpenPage(
                                                "v/${it.id}",
                                            )
                                        }.testTag(TodosTags.page("v/${it.id}")),
                            )
                        }
                    }
                    item(key = "lists-heading") { Heading(stringResource(R.string.todos_lists)) }
                    if (lists.isEmpty()) {
                        item(key = "no-lists") {
                            ListItem(headlineContent = { Text(stringResource(R.string.todos_no_lists)) })
                        }
                    }
                    items(lists, key = { "l-${it.id}" }) {
                        ListItem(
                            headlineContent = { Text(it.name) },
                            trailingContent = {
                                Text(
                                    pluralStringResource(R.plurals.todos_open_count, it.counts.open, it.counts.open),
                                )
                            },
                            modifier =
                                Modifier
                                    .clickable {
                                        onOpenPage(
                                            "l/${it.id}",
                                        )
                                    }.testTag(TodosTags.page("l/${it.id}")),
                        )
                    }
                    item(key = "settings-heading") { Heading(stringResource(R.string.todos_settings)) }
                    item(key = "calendar") {
                        val attention = me.calendarAttention
                        ListItem(
                            headlineContent = { Text(stringResource(R.string.todos_cal_title)) },
                            supportingContent = {
                                val words =
                                    if (attention) R.string.todos_cal_entry_attention else R.string.todos_cal_entry_hint
                                Text(
                                    stringResource(words),
                                    color = if (attention) MaterialTheme.colorScheme.error else Color.Unspecified,
                                )
                            },
                            modifier = Modifier.clickable(onClick = onOpenCalendar).testTag(TodosTags.CALENDAR),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}
