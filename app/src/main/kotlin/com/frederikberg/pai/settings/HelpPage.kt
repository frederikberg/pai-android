package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.HelpEntry
import com.frederikberg.pai.contract.HelpSection
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.HelpState
import com.frederikberg.pai.kit.settings.HelpStore
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.ReportProblemEntry
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.theme.PaiHue
import kotlinx.coroutines.launch

object HelpTags {
    const val SHOW_GUIDE = "help-show-guide"
    const val RETRY = "help-retry"

    fun section(id: String) = "help-section-$id"

    fun entry(id: String) = "help-entry-$id"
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
 * What every part of PAI is, as the server words it for this person, each entry with the glyph it has on this phone and
 * opening in place; then the welcome guide again and the way to report a problem.
 */
@Composable
fun ColumnScope.HelpPage(
    state: HelpState,
    sections: List<HelpSection>,
    onShowGuide: () -> Unit,
    onRetry: () -> Unit,
) {
    if (state.document == null) {
        val error = state.error
        if (error == null) {
            LoadingText()
        } else {
            NoticeCard(
                stringResource(R.string.settings_help_load_failed, error),
                Modifier.testTag(HelpTags.RETRY),
                hue = PaiHue.Red,
                action = NoticeAction(stringResource(R.string.settings_retry), onRetry),
            )
        }
    }
    sections.forEach { section ->
        PageSection(section.title, section.lead, Modifier.testTag(HelpTags.section(section.id))) {
            section.entries.forEach { HelpEntryRow(it) }
        }
    }
    PaiButton(
        stringResource(R.string.settings_help_show_guide),
        onShowGuide,
        Modifier.fillMaxWidth().padding(top = 20.dp).testTag(HelpTags.SHOW_GUIDE),
        style = PaiButtonStyle.Tonal,
        enabled = state.document?.guide?.isNotEmpty() == true,
    )
    PageIntro(stringResource(R.string.settings_help_report), Modifier.padding(top = 20.dp))
    PaiGroup(Modifier.padding(bottom = 16.dp)) { ReportProblemEntry(squareIcon = true) }
}

/** One entry: its glyph, its name, and under it, once opened, what it is. */
@Composable
fun HelpEntryRow(entry: HelpEntry) {
    var open by rememberSaveable(entry.id) { mutableStateOf(false) }
    PaiRow(
        title = entry.name,
        modifier = Modifier.testTag(HelpTags.entry(entry.id)),
        leading = { Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) { HelpSymbol(entry.symbol) } },
        second = if (open) entry.text else null,
        secondLines = Int.MAX_VALUE,
        opens = RowOpens.Here(open),
        onClick = { open = !open },
    )
}
