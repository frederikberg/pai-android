package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.modelCatalog
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.settings.SettingsState
import com.frederikberg.pai.sessions.ChoiceSection
import com.frederikberg.pai.sessions.ModelChoice
import com.frederikberg.pai.sessions.ModelChoices
import com.frederikberg.pai.sessions.modelSections
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

object NewSessionsTags {
    const val NOTE = "new-sessions-note"
}

/** "Default" has no id of its own in the setting; the list needs one. */
private const val NO_CHOICE = ""

/** The model new sessions start on, with its thinking level, as the person's setting; a read of the registry and of the catalogue. */
@Composable
fun NewSessionsRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val settings = remember(graph, connection) { graph.settingsStore(connection) }
    val state by settings.state.collectAsState()
    val catalogs = remember(graph, connection) { graph.modelCatalog(connection) }
    val catalog by catalogs.catalog.collectAsState()
    LaunchedEffect(Unit) {
        settings.load()
        catalogs.refresh()
    }
    NewSessionsPage(
        state = state,
        catalog = catalog,
        onStart = { model, thinking ->
            graph.appScope.launch {
                settings.update(
                    mapOf(
                        SettingsState.START_MODEL to (model?.let(::JsonPrimitive) ?: JsonNull),
                        SettingsState.START_THINKING to (thinking?.let(::JsonPrimitive) ?: JsonNull),
                    ),
                )
            }
        },
        onRetry = { graph.appScope.launch { settings.load() } },
        onBack = onBack,
    )
}

/**
 * The same grouped choice the new-session screen offers, minus what that screen decides for one session. A choice
 * that cannot start now is kept, and the server's own line says that new sessions start on Default meanwhile.
 */
@Composable
fun NewSessionsPage(
    state: SettingsState,
    catalog: SessionModelsResponse?,
    onStart: (model: String?, thinking: String?) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    SettingsPageFrame(stringResource(SettingsPage.NewSessions.title), state.refusal, onBack) {
        PageIntro(stringResource(R.string.settings_new_sessions_intro))
        if (catalog == null || !state.isLoaded) {
            LoadPlaceholder(state.loadError, onRetry)
            return@SettingsPageFrame
        }
        val chosen = catalog.models.firstOrNull { it.id == state.startModel }
        val default = ModelChoice(NO_CHOICE, stringResource(R.string.settings_new_sessions_default))
        val levels = chosen?.effortLevels.orEmpty()
        ModelChoices(
            sections =
                listOf(ChoiceSection(listOf(default))) + modelSections(catalog.models, catalog.groups, catalog.mistralOffer),
            selectedModel = state.startModel ?: NO_CHOICE,
            thinkingLevels =
                if (levels.isEmpty()) {
                    emptyList()
                } else {
                    listOf(ModelChoice(NO_CHOICE, stringResource(R.string.settings_new_sessions_default))) +
                        levels.map { ModelChoice(it, NewSessionRules.effortLabel(it)) }
                },
            selectedThinking = state.startThinking ?: NO_CHOICE,
            loaded = true,
            busy = false,
            onModel = { id -> onStart(id.ifEmpty { null }, null) },
            onThinking = { level -> onStart(state.startModel, level.ifEmpty { null }) },
        )
        catalog.start?.takeIf { !it.available }?.note?.let {
            Text(
                it,
                style = PaiType.body2,
                color = PaiColors.current.on2,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp).testTag(NewSessionsTags.NOTE),
            )
        }
    }
}
