package com.frederikberg.pai.newsession

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.FolderBrowser

object FolderPickerTags {
    const val CHOOSE = "folder-picker-choose"
    const val UP = "folder-picker-up"
}

/**
 * Choosing the folder a session starts in: the favourites first, then the folders inside the one
 * shown. Opening a folder lists it; "Use this folder" takes the one shown.
 */
@Composable
fun FolderPicker(
    browser: FolderBrowser,
    onOpen: (String) -> Unit,
    onChoose: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val here = browser.listing?.path
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(here ?: stringResource(R.string.compose_folder)) },
        text = {
            Column {
                browser.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(browser.favorites, key = { "fav:$it" }) { path ->
                        FolderRow(
                            path,
                            path,
                            favorite = true,
                            onOpen = { onOpen(path) },
                            onFavorite = { onFavorite(path, false) },
                        )
                    }
                    if (browser.favorites.isNotEmpty()) item(key = "divider") { HorizontalDivider() }
                    browser.parent?.let { parent ->
                        item(key = "up") {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.compose_folder_up)) },
                                leadingContent = { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null) },
                                modifier = Modifier.testTag(FolderPickerTags.UP).clickableRow { onOpen(parent) },
                            )
                        }
                    }
                    items(browser.listing?.directories.orEmpty(), key = { "dir:$it" }) { name ->
                        val path = (here?.trimEnd('/') ?: "") + "/" + name
                        FolderRow(
                            name,
                            path,
                            favorite = path in browser.favorites,
                            onOpen = { onOpen(path) },
                            onFavorite = { onFavorite(path, path !in browser.favorites) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { here?.let(onChoose) },
                enabled = here != null && !browser.loading,
                modifier = Modifier.testTag(FolderPickerTags.CHOOSE),
            ) { Text(stringResource(R.string.compose_folder_use)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.compose_cancel)) } },
    )
}

@Composable
private fun FolderRow(
    label: String,
    path: String,
    favorite: Boolean,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(label) },
        trailingContent = {
            IconButton(onClick = onFavorite) {
                Icon(
                    Icons.Filled.Star,
                    tint = MaterialTheme.colorScheme.run { if (favorite) primary else outlineVariant },
                    contentDescription =
                        stringResource(
                            if (favorite) R.string.compose_folder_unfavorite else R.string.compose_folder_favorite,
                            path,
                        ),
                )
            }
        },
        modifier = Modifier.clickableRow(onOpen),
    )
}

private fun Modifier.clickableRow(onClick: () -> Unit): Modifier = clickable(onClick = onClick)
