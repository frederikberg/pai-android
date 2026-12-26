package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.HelpEntry
import com.frederikberg.pai.contract.HelpSection
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.HelpState
import com.frederikberg.pai.kit.settings.HelpStore
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.ReportProblemEntry
import kotlinx.coroutines.launch

object HelpTags {
    const val SHOW_GUIDE = "help-show-guide"
    const val RETRY = "help-retry"

    fun section(id: String) = "help-section-$id"
}

/** Settings > Help wired to the connection: the words are read once and kept for the sign-in. */
@Composable
fun HelpRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val store = graph.helpStore(connection)
    val state by store.state.collectAsState()
    val capabilities by connection.me.capabilities.collectAsState()
    LaunchedEffect(store) { store.load() }
    SettingsPageFrame(stringResource(SettingsPage.Help.title), refusal = null, onBack = onBack) {
        HelpPage(
            state = state,
            sections = state.document?.let { HelpStore.sections(it.sections, capabilities) }.orEmpty(),
            onShowGuide = store::showGuide,
            onRetry = { graph.appScope.launch { store.load() } },
        )
    }
}

/**
 * What every part of PAI is, as the server words it for this person, each entry with the glyph it
 * has on this phone; first the way back into the welcome guide.
 */
@Composable
fun ColumnScope.HelpPage(
    state: HelpState,
    sections: List<HelpSection>,
    onShowGuide: () -> Unit,
    onRetry: () -> Unit,
) {
    PageSection(stringResource(R.string.settings_help_guide), stringResource(R.string.settings_scope_this_phone)) {
        Text(stringResource(R.string.settings_help_guide_text), style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = onShowGuide,
            enabled = state.document?.guide?.isNotEmpty() == true,
            modifier = Modifier.testTag(HelpTags.SHOW_GUIDE),
        ) { Text(stringResource(R.string.settings_help_show_guide)) }
    }
    if (state.document == null) {
        if (state.error == null) {
            Text(stringResource(R.string.settings_loading))
        } else {
            Text(
                stringResource(R.string.settings_help_load_failed, state.error.orEmpty()),
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(onClick = onRetry, modifier = Modifier.testTag(HelpTags.RETRY)) {
                Text(stringResource(R.string.settings_retry))
            }
        }
    }
    sections.forEach { section ->
        Column(Modifier.testTag(HelpTags.section(section.id)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PageSection(section.title, scope = null, footer = null) {
                Text(
                    section.lead,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                section.entries.forEach { HelpEntryRow(it) }
            }
        }
    }
    PaiGroup { ReportProblemEntry(squareIcon = true) }
}

/** One entry: its glyph in a fixed column, its name, and what it is. */
@Composable
fun HelpEntryRow(entry: HelpEntry) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
        modifier = Modifier.semantics(mergeDescendants = true) {},
    ) {
        Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) { HelpSymbol(entry.symbol) }
        Column(Modifier.weight(1f)) {
            Text(entry.name, style = MaterialTheme.typography.titleSmall)
            Text(
                entry.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
