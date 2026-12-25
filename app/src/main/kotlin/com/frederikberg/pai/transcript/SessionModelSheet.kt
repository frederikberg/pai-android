package com.frederikberg.pai.transcript

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.composer.ModelLabels
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.transcript.ModelSwitchOutcome
import com.frederikberg.pai.kit.transcript.SessionModelRemote
import com.frederikberg.pai.kit.transcript.SessionModelSwitch
import com.frederikberg.pai.kit.transcript.SessionModelSwitchStore
import kotlinx.coroutines.launch

object ModelSheetTags {
    const val SHEET = "session-model-sheet"
    const val ERROR = "session-model-error"
    const val STALE_NOTE = "session-model-stale-note"

    fun model(id: String) = "session-model-option-$id"

    fun thinking(level: String) = "session-model-thinking-$level"
}

/** One choice of the picker: its name and whether it is what the session runs on. */
data class ModelChoice(
    val id: String,
    val label: String,
)

/**
 * The picker the header's model chip opens: one tap on a model switches this session to it. An API
 * session also lists the thinking levels of its model, and stays open after a pick because the levels
 * depend on the model just chosen. [busy] holds every row while a switch is on its way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionModelSheet(
    models: List<ModelChoice>,
    selectedModel: String?,
    thinkingLevels: List<ModelChoice>,
    selectedThinking: String?,
    loaded: Boolean,
    busy: Boolean,
    error: String?,
    onModel: (String) -> Unit,
    onThinking: (String) -> Unit,
    onDismiss: () -> Unit,
    staleNote: String? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = Modifier.testTag(ModelSheetTags.SHEET)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.transcript_model_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            if (!loaded && models.isEmpty()) {
                Text(
                    stringResource(R.string.transcript_model_loading),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            models.forEach { Choice(it, it.id == selectedModel, !busy, ModelSheetTags.model(it.id)) { onModel(it.id) } }
            if (thinkingLevels.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text(
                    stringResource(R.string.transcript_model_thinking),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                thinkingLevels.forEach {
                    Choice(it, it.id == selectedThinking, !busy, ModelSheetTags.thinking(it.id)) { onThinking(it.id) }
                }
            }
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag(ModelSheetTags.ERROR),
                )
            }
            staleNote?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag(ModelSheetTags.STALE_NOTE),
                )
            }
            Text(
                stringResource(R.string.transcript_model_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Button(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp),
            ) { Text(stringResource(R.string.transcript_model_done)) }
        }
    }
}

@Composable
private fun Choice(
    choice: ModelChoice,
    selected: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(choice.label) },
        trailingContent = if (selected) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
        modifier =
            Modifier
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
                .testTag(tag),
    )
}

/**
 * The picker for one open session, wired to the server: reads the catalogue when it opens, switches
 * on a tap and closes after a Claude pick. A refusal stays in the sheet in the server's own words,
 * because a notice would sit beneath it.
 */
@Composable
fun SessionModelPicker(
    sessionId: String,
    session: Session?,
    status: SseStatusEvent?,
    remote: SessionModelRemote,
    onNotice: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val store = remember(sessionId) { SessionModelSwitchStore(sessionId, remote) }
    val state by store.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(store) { store.load() }

    val apiSession = SessionModelSwitch.isApiSession(session)
    // What this sheet picked shows before the session row catches up with the status stream.
    var pickedModel by remember { mutableStateOf<String?>(null) }
    var pickedThinking by remember { mutableStateOf<String?>(null) }
    var thinkingPicked by remember { mutableStateOf(false) }

    if (apiSession) {
        val catalog = state.catalog?.ultrafast
        val (rowModel, rowThinking) = SessionModelSwitch.apiChoice(session, catalog)
        val model = pickedModel ?: rowModel
        val thinking = if (thinkingPicked || pickedModel != null) pickedThinking else rowThinking
        val levels =
            catalog
                ?.models
                ?.firstOrNull { it.id == model }
                ?.effortLevels
                .orEmpty()
        SessionModelSheet(
            models = catalog?.models.orEmpty().map { ModelChoice(it.id, NewSessionRules.apiModelLabel(it.id)) },
            selectedModel = model,
            thinkingLevels = levels.map { ModelChoice(it, NewSessionRules.effortLabel(it)) },
            selectedThinking = thinking,
            loaded = state.catalog != null,
            busy = state.busy,
            error = state.error,
            onModel = { id ->
                if (id != model) {
                    scope.launch {
                        if (store.chooseApi(id, null)) {
                            pickedModel = id
                            pickedThinking = null
                        }
                    }
                }
            },
            onThinking = { level ->
                val current = model ?: return@SessionModelSheet
                scope.launch {
                    if (store.chooseApi(current, level)) {
                        pickedModel = current
                        pickedThinking = level
                        thinkingPicked = true
                    }
                }
            },
            onDismiss = onDismiss,
        )
    } else {
        val current = SessionModelSwitch.currentAlias(session, status)
        val options = SessionModelSwitch.options(state.catalog, session)
        val stale = SessionModelSwitch.staleness(state.catalog, session, status)
        SessionModelSheet(
            models =
                options.map {
                    ModelChoice(
                        it.id,
                        stale?.takeIf { s -> s.first == it.id }?.second?.rowLabel(it.label)
                            ?: ModelLabels.pickerLabel(it),
                    )
                },
            selectedModel = current,
            thinkingLevels = emptyList(),
            selectedThinking = null,
            loaded = state.catalog != null,
            busy = state.busy,
            error = state.error,
            onModel = { id ->
                scope.launch {
                    when (
                        val outcome =
                            store.choose(
                                id,
                                current,
                                options.firstOrNull { it.id == id }?.let { it.versionLabel ?: it.label } ?: id,
                                catchUp = stale?.first == id,
                            )
                    ) {
                        ModelSwitchOutcome.Unchanged, ModelSwitchOutcome.Switched -> onDismiss()
                        is ModelSwitchOutcome.NextLaunch -> {
                            onDismiss()
                            onNotice(outcome.text)
                        }
                        ModelSwitchOutcome.Failed -> Unit
                    }
                }
            },
            onThinking = {},
            onDismiss = onDismiss,
            staleNote = stale?.let { (name, s) -> s.note(options.firstOrNull { it.id == name }?.label ?: name) },
        )
    }
}
