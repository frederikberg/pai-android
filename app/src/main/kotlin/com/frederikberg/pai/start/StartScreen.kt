package com.frederikberg.pai.start

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.live.OfflineNotice
import com.frederikberg.pai.kit.nav.WaitingThing
import com.frederikberg.pai.notifications.NotificationsBell
import com.frederikberg.pai.ui.OfflineCapsule
import com.frederikberg.pai.ui.kit.AskPill
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.ServiceNotice
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiHue
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

object StartTags {
    const val SETTINGS = "start-settings"
    const val ASK = "start-ask"
    const val SLEEP = "start-sleep"
    const val WAITING = "start-waiting"

    fun tile(id: String) = "start-tile-$id"
}

/** What Home draws. */
data class StartUiState(
    /** The person's first apps, the ones in the navigation bar. */
    val first: List<AppOnHome>,
    /** The others. */
    val rest: List<AppOnHome>,
    val now: LocalDateTime,
    /** The person's first name; null until the server has said who they are. */
    val name: String? = null,
    val offline: OfflineNotice? = null,
    val service: ServiceNotice? = null,
    /** Unread notifications of the whole inbox: the bell's count. */
    val unread: Int = 0,
    val refreshing: Boolean = false,
    /** Set while sleep mode is on: when it ends. */
    val sleepUntil: Instant? = null,
    /** The one thing that waits for the person; null when nothing does. */
    val waiting: WaitingThing? = null,
)

/** Home: a greeting, the way into a new conversation, what goes on in each app, and what waits, if something does. */
@Composable
fun StartScreen(
    state: StartUiState,
    onOpen: (AppTile) -> Unit,
    onSettings: () -> Unit,
    onNotifications: () -> Unit,
    onAsk: (dictate: Boolean) -> Unit,
    onRefresh: () -> Unit,
    onWake: () -> Unit = {},
    onWaiting: (WaitingThing) -> Unit = {},
) {
    val large = isLargeText()
    PaiScaffold(
        topBar = {
            FirstScreenBar(
                title = greeting(state),
                subtitle = if (large) null else PaiTime.longDay(state.now.toLocalDate()),
            ) {
                if (state.sleepUntil == null) NotificationsBell(state.unread, onNotifications)
                PaiIconButton(
                    Sign.Settings.icon,
                    stringResource(R.string.start_settings),
                    onSettings,
                    Modifier.testTag(StartTags.SETTINGS),
                )
            }
        },
        bottomBar =
            state.waiting?.let { thing ->
                { WaitingCard(thing, state.now.atZone(ZoneId.systemDefault()).toInstant(), onWaiting) }
            },
    ) { padding ->
        PaiRefresh(state.refreshing, onRefresh) {
            val scroll = rememberScrollState()
            Column(
                Modifier
                    .fillMaxSize()
                    // What the card at the bottom cuts off fades out, so it reads as going on.
                    .fadesAtBottom { state.waiting != null && scroll.canScrollForward }
                    .verticalScroll(scroll)
                    .padding(padding)
                    .padding(horizontal = 16.dp),
            ) {
                Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    state.offline?.let { OfflineCapsule(it, Modifier.align(Alignment.CenterHorizontally)) }
                    state.service?.let { NoticeCard(it.text, icon = Sign.Warning.filled, action = it.action) }
                    val until = state.sleepUntil
                    if (until == null) {
                        AskPill(
                            onTap = { onAsk(false) },
                            onMic = { onAsk(true) },
                            modifier = Modifier.testTag(StartTags.ASK),
                        )
                    } else {
                        NoticeCard(
                            stringResource(R.string.start_sleep_until, PaiTime.clock(LocalContext.current, until)),
                            Modifier.testTag(StartTags.SLEEP),
                            hue = PaiHue.Indigo,
                            icon = PaiIcons.bedtime,
                            action = NoticeAction(stringResource(R.string.start_sleep_wake), onWake),
                        )
                    }
                }
                if (large) {
                    Column(Modifier.padding(top = 12.dp)) { AppRows(state.first + state.rest, onOpen) }
                } else {
                    Column(Modifier.padding(top = 12.dp)) { LargeTiles(state.first, onOpen) }
                    if (state.rest.isNotEmpty()) {
                        SectionLabel(stringResource(R.string.start_more), inset = 4.dp)
                        SmallTiles(state.rest, onOpen)
                    }
                }
            }
        }
    }
}

/** Fades the last strip of what is drawn to nothing while [fades] says more lies below it. */
private fun Modifier.fadesAtBottom(fades: () -> Boolean): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (fades()) {
                val strip = FADE.toPx()
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Black, Color.Transparent),
                        startY = size.height - strip,
                        endY = size.height,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

private val FADE = 40.dp

@Composable
private fun greeting(state: StartUiState): String {
    val words =
        stringResource(
            when (state.now.hour) {
                in MORNING -> R.string.start_morning
                in AFTERNOON -> R.string.start_afternoon
                else -> R.string.start_evening
            },
        )
    return state.name?.let { stringResource(R.string.start_greeting_name, words, it) } ?: words
}

private val MORNING = 5..10
private val AFTERNOON = 11..17
