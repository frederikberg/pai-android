package com.frederikberg.pai.share

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.paddingAboveKeyboard

object ShareTags {
    const val NEW_SESSION = "share-new-session"
    const val FILTER = "share-filter"
}

/** One session a share can go into. */
data class ShareTarget(
    val id: String,
    val title: String,
)

/** What the share screen shows. */
data class ShareState(
    val text: String?,
    val fileCount: Int,
    /** Null while the list is read. */
    val sessions: List<ShareTarget>?,
    val error: String? = null,
    val signedIn: Boolean = true,
    /** The files are being read and staged; nothing can be picked twice. */
    val staging: Boolean = false,
)

/**
 * Where something shared from another app goes: a session's draft, or the new-session draft. Nothing
 * is sent from here; the person finds it in the composer of the session they picked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareScreen(
    state: ShareState,
    onPick: (ShareTarget?) -> Unit,
    onClose: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf("") }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_share_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.compose_cancel))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().paddingAboveKeyboard(padding)) {
            Text(
                summary(state),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                maxLines = 3,
            )
            when {
                !state.signedIn ->
                    Text(stringResource(R.string.compose_share_signed_out), modifier = Modifier.padding(16.dp))
                state.staging -> CircularProgressIndicator(Modifier.padding(16.dp))
                else -> {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        placeholder = { Text(stringResource(R.string.compose_share_filter)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag(ShareTags.FILTER),
                    )
                    LazyColumn(Modifier.fillMaxSize()) {
                        item(key = "new") {
                            ListItem(
                                headlineContent = { Text(stringResource(R.string.compose_new_session_title)) },
                                leadingContent = { Icon(Icons.Filled.Add, contentDescription = null) },
                                modifier = Modifier.clickable { onPick(null) }.testTag(ShareTags.NEW_SESSION),
                            )
                            HorizontalDivider()
                        }
                        state.error?.let { error ->
                            item(key = "error") {
                                Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                            }
                        }
                        if (state.sessions == null) {
                            item(key = "loading") { CircularProgressIndicator(Modifier.padding(16.dp)) }
                        }
                        items(
                            state.sessions.orEmpty().filter { matches(it, filter) },
                            key = { it.id },
                        ) { target ->
                            ListItem(
                                headlineContent = { Text(target.title, maxLines = 2) },
                                modifier = Modifier.clickable { onPick(target) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun summary(state: ShareState): String {
    val count = state.fileCount
    val files = if (count > 0) pluralStringResource(R.plurals.compose_share_files, count, count) else null
    return listOfNotNull(state.text?.takeIf { it.isNotBlank() }?.let { "“${it.trim()}”" }, files)
        .joinToString(" · ")
        .ifEmpty { stringResource(R.string.compose_share_nothing) }
}

private fun matches(
    target: ShareTarget,
    filter: String,
) = filter.isBlank() || target.title.contains(filter.trim(), ignoreCase = true)
