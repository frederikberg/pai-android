package com.frederikberg.pai.newsession

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.NewSessionPickers
import com.frederikberg.pai.kit.composer.NewSessionRules

object NewSessionTags {
    const val CLAUDE_BANNER = "new-session-claude-banner"
    const val FOLDER = "new-session-folder"
    const val MODEL = "new-session-model"
    const val NO_MEMORY = "new-session-no-memory"
    const val STARTING = "new-session-starting"
}

/** What the new-session screen shows. */
data class NewSessionState(
    /** Null while the catalogue is read. */
    val pickers: NewSessionPickers?,
    val loadError: String? = null,
    /** The folder a custom session starts in, null for the type's own. */
    val workingDir: String? = null,
    val claudeSignedOut: Boolean = false,
    /** The first message is queued and the session not created yet. */
    val starting: Boolean = false,
)

/**
 * Starting a session: what kind, on which model and effort, in which folder, with or without memory,
 * and the first message in the composer at the bottom. Every choice is kept in the new-session draft,
 * so another device opening the same screen shows them too; the no-memory switch alone stays here.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewSessionScreen(
    state: NewSessionState,
    onBack: () -> Unit,
    onType: (String) -> Unit,
    onModel: (String?) -> Unit,
    onThinking: (String?) -> Unit,
    onNoMemory: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    usageBadge: @Composable () -> Unit,
    composer: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.compose_new_session_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = { usageBadge() },
            )
        },
        // A bottom bar gets no insets from the Scaffold: the keyboard, or else the gesture bar, lifts it.
        bottomBar = {
            composer(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)))
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.claudeSignedOut) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().testTag(NewSessionTags.CLAUDE_BANNER),
                ) {
                    Text(
                        stringResource(R.string.compose_claude_signed_out),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
            state.loadError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            val pickers = state.pickers ?: return@Column
            Section(stringResource(R.string.compose_kind)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pickers.types.forEach { type ->
                        FilterChip(
                            selected = state.workingDir == null && pickers.selectedType == type.id,
                            onClick = { onType(type.id) },
                            label = { Text(type.name) },
                        )
                    }
                    FilterChip(
                        selected = state.workingDir != null,
                        onClick = onPickFolder,
                        label = {
                            Text(state.workingDir?.let(::folderName) ?: stringResource(R.string.compose_folder))
                        },
                        modifier = Modifier.testTag(NewSessionTags.FOLDER),
                    )
                }
                state.workingDir?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Section(stringResource(R.string.compose_model)) {
                ModelPicker(pickers, onModel)
                if (pickers.effortLevels.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = pickers.selectedThinking == null,
                            onClick = { onThinking(null) },
                            label = {
                                Text(
                                    pickers.resolvedThinking?.let {
                                        stringResource(R.string.compose_default_named, NewSessionRules.effortLabel(it))
                                    } ?: stringResource(R.string.compose_default),
                                )
                            },
                        )
                        pickers.effortLevels.forEach { level ->
                            FilterChip(
                                selected = pickers.selectedThinking == level,
                                onClick = { onThinking(level) },
                                label = { Text(NewSessionRules.effortLabel(level)) },
                            )
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.compose_no_memory), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.compose_no_memory_explained),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = pickers.noMemory,
                    onCheckedChange = onNoMemory,
                    modifier = Modifier.testTag(NewSessionTags.NO_MEMORY),
                )
            }
            if (state.starting) {
                Text(
                    stringResource(R.string.compose_starting),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag(NewSessionTags.STARTING),
                )
            }
        }
    }
}

@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        content()
    }
}

@Composable
private fun ModelPicker(
    pickers: NewSessionPickers,
    onModel: (String?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val default = pickers.models.firstOrNull { it.id == null }?.label ?: stringResource(R.string.compose_default)
    val current =
        pickers.models.firstOrNull { it.id == pickers.selectedModel && it.id != null }?.label
            ?: pickers.resolvedModel?.let { resolved ->
                val label = pickers.models.firstOrNull { it.id == resolved }?.label ?: resolved
                stringResource(R.string.compose_default_named, label)
            }
            ?: default
    OutlinedButton(onClick = { open = true }, modifier = Modifier.testTag(NewSessionTags.MODEL)) {
        Text(current)
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            pickers.models.forEach { option ->
                DropdownMenuItem(
                    text = { Text(if (option.id == null) default else option.label) },
                    enabled = !option.disabled,
                    onClick = {
                        open = false
                        onModel(option.id)
                    },
                )
            }
        }
    }
}

/** The last segment of a folder path, as a chip names it. */
private fun folderName(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
