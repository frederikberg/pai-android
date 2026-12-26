package com.frederikberg.pai.sessions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch

object ModelSheetTags {
    const val SHEET = "session-model-sheet"
    const val ERROR = "session-model-error"
    const val STALE_NOTE = "session-model-stale-note"

    fun model(id: String) = "session-model-option-$id"

    fun thinking(level: String) = "session-model-thinking-$level"
}

/** One choice of the picker: its name, and one word on how it compares where the server has one. */
data class ModelChoice(
    val id: String,
    val label: String,
    val hint: String? = null,
)

/**
 * The model picker: one tap on a model takes it. Where the chosen model can think more or less, its levels stand as
 * chips under it. [busy] holds every row while a switch is on its way.
 */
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
    title: String = stringResource(R.string.transcript_model_title),
    footer: String? = stringResource(R.string.transcript_model_footer),
) {
    PaiSheet(onDismiss, Modifier.testTag(ModelSheetTags.SHEET), title = title) {
        if (!loaded && models.isEmpty()) LoadingText(Modifier.padding(horizontal = 4.dp))
        if (models.isNotEmpty()) {
            PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                models.forEach { choice ->
                    val chosen = choice.id == selectedModel
                    Column {
                        PaiRow(
                            title = choice.label,
                            second = choice.hint,
                            trailing = { PaiRadio(chosen) },
                            modifier =
                                Modifier
                                    .selectable(chosen, enabled = !busy, role = Role.RadioButton) {
                                        onModel(choice.id)
                                    }.testTag(ModelSheetTags.model(choice.id)),
                        )
                        if (chosen && thinkingLevels.isNotEmpty()) {
                            Text(
                                stringResource(R.string.transcript_model_thinking),
                                style = PaiType.label,
                                color = PaiColors.current.on2,
                                modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
                            )
                            ChipRow(Modifier.padding(bottom = 8.dp)) {
                                thinkingLevels.forEach { level ->
                                    PaiChip(
                                        level.label,
                                        Modifier.testTag(ModelSheetTags.thinking(level.id)),
                                        selected = level.id == selectedThinking,
                                        onClick = if (busy) null else ({ onThinking(level.id) }),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        error?.let { Note(it, PaiColors.current.red.text, Modifier.testTag(ModelSheetTags.ERROR)) }
        staleNote?.let { Note(it, PaiColors.current.on2, Modifier.testTag(ModelSheetTags.STALE_NOTE)) }
        footer?.let { Note(it, PaiColors.current.on2) }
    }
}

@Composable
private fun Note(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) = Text(text, style = PaiType.body2, color = color, modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp))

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
            models =
                catalog?.models.orEmpty().map {
                    ModelChoice(it.id, it.label.ifEmpty { NewSessionRules.apiModelLabel(it.id) }, it.hint)
                },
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
