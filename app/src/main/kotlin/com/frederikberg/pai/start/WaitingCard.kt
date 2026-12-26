package com.frederikberg.pai.start

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.alarm.alarmStore
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.nav.WaitingThing
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.openitems.OpenItemCardRoute
import com.frederikberg.pai.openitems.openItems
import com.frederikberg.pai.sessions.sessionList
import com.frederikberg.pai.todos.lateToday
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.ceil

/** How long a card that has just come up takes no tap: the finger was on its way to what stood there before. */
private const val SETTLE_MS = 400L

/**
 * The one thing that waits for the person. It stands under everything else on Home, above the navigation bar: coming or
 * going, it moves nothing a finger may be on its way to.
 */
@Composable
internal fun WaitingCard(
    thing: WaitingThing,
    now: Instant,
    onOpen: (WaitingThing) -> Unit,
    modifier: Modifier = Modifier,
) = key(thing.key) {
    val colors = PaiColors.current
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SETTLE_MS)
        settled = true
    }
    val look = look(thing, now)
    PaiCard(
        modifier
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)
            .border(1.5.dp, colors.accentContainer, PaiShapes.card)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        PaiRow(
            title = AnnotatedString(look.title),
            titleStyle = PaiType.row.written,
            titleLines = 3,
            second =
                AnnotatedString(
                    look.line,
                    SpanStyle(color = colors.hue(look.tone).text, fontWeight = FontWeight.SemiBold),
                ),
            leading = { IconSquare(look.icon, look.hue) },
            opens = RowOpens.Place,
            modifier = Modifier.testTag(StartTags.WAITING),
            onClick = { if (settled) onOpen(thing) },
        )
    }
}

private class WaitingLook(
    val icon: Int,
    val hue: PaiHue,
    val title: String,
    val line: String,
    val tone: PaiHue,
)

@Composable
private fun look(
    thing: WaitingThing,
    now: Instant,
): WaitingLook {
    val context = LocalContext.current
    return when (thing) {
        is WaitingThing.Question ->
            WaitingLook(
                Sign.Question.filled,
                PaiHue.Amber,
                thing.item.title,
                stringResource(R.string.sessions_state_blocked),
                PaiHue.Amber,
            )
        is WaitingThing.Conversation ->
            WaitingLook(
                Sign.Session.filled,
                PaiHue.Blue,
                thing.title ?: stringResource(R.string.sessions_new),
                stringResource(R.string.sessions_state_blocked),
                PaiHue.Amber,
            )
        is WaitingThing.Ring -> {
            val minutes = ceil(Duration.between(now, thing.at).seconds / 60.0).toInt().coerceAtLeast(1)
            WaitingLook(
                Sign.Alarm.filled,
                PaiHue.Amber,
                thing.name.ifBlank { stringResource(R.string.app_alarm) },
                stringResource(R.string.start_rings_in, minutes, PaiTime.clock(context, thing.at)),
                PaiHue.Amber,
            )
        }
        is WaitingThing.Late -> {
            val since = PaiTime.day(context, thing.since)
            WaitingLook(
                Sign.Todos.icon,
                PaiHue.Green,
                thing.title,
                if (thing.others == 0) {
                    stringResource(R.string.start_late_since, since)
                } else {
                    stringResource(R.string.start_late_since_more, since, thing.others)
                },
                PaiHue.Red,
            )
        }
    }
}

/** The question itself, answered over Home, with the way into the conversation it comes from. */
@Composable
internal fun QuestionSheet(
    graph: AppGraph,
    connection: Connection,
    itemId: String,
    onConversation: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val state by remember(connection) { graph.openItems(connection) }.state.collectAsState()
    val item = state.openItems.firstOrNull { it.id == itemId }
    LaunchedEffect(item == null) { if (item == null) onDismiss() }
    if (item == null) return
    PaiSheet(onDismiss, title = stringResource(R.string.sessions_state_blocked)) { sheet ->
        Column(Modifier.padding(horizontal = 16.dp)) {
            OpenItemCardRoute(graph, connection, item)
            item.owner.sessionId?.let { sessionId ->
                PaiButton(
                    stringResource(R.string.start_open_conversation),
                    { sheet.close { onConversation(sessionId) } },
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                    PaiButtonStyle.Text,
                )
            }
        }
    }
}

/**
 * What waits for the person, null while nothing does. [awake] is false in sleep mode, which puts the sessions and what
 * they ask away; [apps] are the apps this person has on Home.
 */
@Composable
internal fun waitingThing(
    graph: AppGraph,
    connection: Connection,
    apps: Set<String>,
    awake: Boolean,
    now: Instant,
): WaitingThing? {
    val items by remember(connection) { graph.openItems(connection) }.state.collectAsState()
    val sessions by remember(connection) { graph.sessionList(connection) }.state.collectAsState()
    val alarms by remember(connection) { graph.alarmStore(connection) }.state.collectAsState()
    val todos by remember(connection) { graph.todosStore(connection) }.state.collectAsState()
    val talks = awake && AppRegistry.SESSIONS in apps
    val rings =
        remember(alarms.alarms) {
            alarms.alarms.map { WaitingThing.Ring(it.id, it.name, AlarmTime.parse(it.fireAt)) }
        }
    val late =
        remember(todos) {
            lateToday(todos).mapNotNull { row ->
                val day = row.todo.whenDay?.date ?: return@mapNotNull null
                WaitingThing.Late(row.todo.number, row.title, LocalDate.parse(day), others = 0)
            }
        }
    return WaitingThing.first(
        questions = if (talks) items.openItems else emptyList(),
        sessions = if (talks) sessions.rows else emptyList(),
        rings = if (AppRegistry.ALARM in apps) rings else emptyList(),
        late = if (AppRegistry.TODOS in apps) late else emptyList(),
        now = now,
    )
}
