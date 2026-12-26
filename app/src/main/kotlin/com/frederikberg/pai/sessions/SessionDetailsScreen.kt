package com.frederikberg.pai.sessions

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.SessionRows
import com.frederikberg.pai.kit.transcript.ApiSessionModelRemote
import com.frederikberg.pai.kit.transcript.SessionModelSwitchStore
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.usage.usageStore

/** How much of the week is used, for the bar in the details. */
data class PlanUsage(
    val percent: Double,
    val level: UsagePaceLevel?,
)

@Composable
fun SessionDetailsRoute(
    graph: AppGraph,
    connection: Connection,
    sessionId: String,
    nav: AppNavigator,
) {
    val directory = remember(connection) { graph.sessionDirectory(connection) }
    val session by remember(sessionId) { directory.session(sessionId) }.collectAsState()
    LaunchedEffect(sessionId) { directory.refresh(sessionId) }
    val models = remember(sessionId) { SessionModelSwitchStore(sessionId, ApiSessionModelRemote(connection.api)) }
    val catalog by models.state.collectAsState()
    LaunchedEffect(models) { models.load() }
    val usage = remember(connection) { graph.usageStore(connection) }
    val usageState by usage.state.collectAsState()
    LaunchedEffect(usage) { usage.refresh() }
    val context = LocalContext.current
    val copied = stringResource(R.string.sessions_details_id_copied)
    val share = usageState.guest?.share
    val week = usageState.usage?.sevenDay
    SessionDetailsScreen(
        session = session,
        catalog = catalog.catalog,
        usage =
            share?.let { PlanUsage(it.percent, it.level) }
                ?: week?.let { PlanUsage(it.utilization, it.pace?.level) },
        onBack = nav::back,
        onCopyId = { id ->
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(id, id))
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) graph.notices.show(copied)
        },
    )
}

/** The facts about one session that have no place in its list row. */
@Composable
fun SessionDetailsScreen(
    session: Session?,
    catalog: SessionModelsResponse?,
    usage: PlanUsage?,
    onBack: () -> Unit,
    onCopyId: (String) -> Unit,
) {
    val context = LocalContext.current
    PaiScaffold(topBar = { PushedBar(stringResource(R.string.sessions_details_title), onBack) }) { padding ->
        if (session == null) {
            LoadingText()
            return@PaiScaffold
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                momentOf(session.createdAt)?.let {
                    Fact(R.string.sessions_details_started, PaiTime.dayAndClock(context, it))
                }
                sessionModelName(session, catalog)?.let { Fact(R.string.sessions_model, it) }
                session.workingDir?.let {
                    PaiRow(title = stringResource(R.string.sessions_details_folder), second = it, secondLines = 3)
                }
                SessionRows.tokens(session.sessionTokens)?.let { Fact(R.string.sessions_details_tokens, it) }
                session.activityCounts?.takeIf { it.agents > 0 || it.tasks > 0 }?.let {
                    Fact(
                        R.string.sessions_details_helpers,
                        stringResource(R.string.sessions_details_helpers_value, it.agents, it.tasks),
                    )
                }
                usage?.let { UsageRow(it) }
                session.claudeSessionId?.let { id ->
                    PaiRow(
                        title = stringResource(R.string.sessions_details_id),
                        second = id,
                        secondLines = 3,
                        trailing = {
                            PaiIconButton(
                                PaiIcons.contentCopy,
                                stringResource(R.string.sessions_details_copy_id),
                                { onCopyId(id) },
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun Fact(
    words: Int,
    value: String,
) = PaiRow(title = stringResource(words), value = value)

@Composable
private fun UsageRow(usage: PlanUsage) {
    Column {
        PaiRow(
            title = stringResource(R.string.sessions_details_usage),
            second = stringResource(R.string.sessions_details_usage_value, usage.percent.toInt()),
        )
        Box(
            Modifier
                .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(PaiColors.current.fieldHigh),
        ) {
            Box(
                Modifier
                    .fillMaxWidth((usage.percent / 100).coerceIn(0.0, 1.0).toFloat())
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(PaiColors.roles.paceFill(usage.level)),
            )
        }
    }
}
