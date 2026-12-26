package com.frederikberg.pai.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.alarm.alarmStore
import com.frederikberg.pai.kit.alarm.AlarmStore
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.notifications.Arrival
import com.frederikberg.pai.kit.notifications.NotificationTarget
import com.frederikberg.pai.kit.notifications.channelIn
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.LocalNoticeBoard
import com.frederikberg.pai.ui.kit.NoticeBoard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.launch

object ArrivalBannerTags {
    const val BANNER = "arrival-banner"
    const val ALARM = "alarm-strip"
    const val ALARM_STOP = "alarm-strip-stop"
    const val ALARM_SNOOZE = "arrival-alarm-snooze"
}

/** The height of a bar with its buttons; what appears over every screen stays under it. */
private val BAR = 64.dp

/**
 * What is shown over any screen, mounted once above the navigation: a ringing alarm's strip with Snooze and Stop, and a
 * notification arriving while the app is open (the server pushes nothing to a phone in use). A press on the
 * banner opens what it is about, a swipe up takes it away. It also starts what runs while someone is signed in:
 * presence, and taking back tray notifications read elsewhere.
 */
@Composable
fun ArrivalBannerOverlay(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(graph, connection) { graph.startNotificationsRuntime(connection) }
    val banners = graph.arrivalBanners(connection)
    val arrival by banners.current.collectAsState()
    // The open list takes the arrival in itself.
    val store = graph.notificationsStore(connection)
    val listOpen by store.isOpen.collectAsState()
    val kinds by store.state.collectAsState()
    val alarms = remember(graph, connection) { graph.alarmStore(connection) }
    val alarmState by alarms.state.collectAsState()
    val scope = rememberCoroutineScope()
    val inFront by graph.lifecycle.inFront.collectAsState()
    LaunchedEffect(alarms, inFront) { if (inFront) alarms.refresh() }
    val shown = arrival?.takeIf { !listOpen }
    val ringing = alarmState.ringing
    val ring = ringing.firstOrNull()
    val board = LocalNoticeBoard.current
    val strip: (@Composable () -> Unit)? =
        remember(ring?.name, ring == null, alarms, nav, scope) {
            if (ring == null) {
                null
            } else {
                {
                    AlarmStrip(
                        ring.name.takeIf { it.isNotBlank() },
                        onOpen = { nav.openLink(DeepLink.Alarm()) },
                        onStop = { scope.launch { alarms.dismissRinging() } },
                        onSnooze = { scope.launch { alarms.snooze(ring.name) } },
                    )
                }
            }
        }
    // Every screen makes room for the strip under its bar, so that it covers nothing.
    DisposableEffect(board, strip) {
        board?.setStrip(NoticeBoard.ALARM_SLOT, strip)
        onDispose { board?.setStrip(NoticeBoard.ALARM_SLOT, null) }
    }
    val over = strip?.takeIf { board?.stripHasPlace != true }
    if (shown == null && over == null) return
    Column(modifier.fillMaxWidth().padding(top = BAR)) {
        over?.invoke()
        if (shown != null) {
            ArrivalBanner(
                shown,
                channel = shown.notification?.channelIn(kinds.feedKinds),
                onOpen = {
                    banners.dismiss()
                    val notification = shown.notification
                    when (val target = notification?.let(NotificationTarget::of)) {
                        is NotificationTarget.Session -> {
                            store.launch { markRead(notification.id) }
                            nav.openSession(target.sessionId, target.messageId, target.notificationId)
                        }
                        is NotificationTarget.Link -> {
                            store.launch { markRead(notification.id) }
                            nav.openLink(target.link)
                        }
                        else -> nav.openLink(DeepLink.Notifications)
                    }
                },
                onDismiss = banners::dismiss,
            )
        }
    }
}

/** "Alarm: <name>" with Snooze and Stop, for as long as it rings; in large text the two stand under the words. */
@Composable
fun AlarmStrip(
    name: String?,
    onOpen: () -> Unit,
    onStop: () -> Unit,
    onSnooze: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val red = PaiColors.current.red
    val words: @Composable (Modifier) -> Unit = {
        Row(
            it,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PaiIcon(Sign.Alarm.filled, null, tint = red.text)
            Text(
                name?.let { stringResource(R.string.notifications_alarm_ringing, it) }
                    ?: stringResource(R.string.notifications_alarm_ringing_unnamed),
                style = PaiType.row,
                color = red.text,
            )
        }
    }
    val buttons: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PaiButton(
                stringResource(R.string.places_alarm_snooze, AlarmStore.SNOOZE_MINUTES),
                onSnooze,
                Modifier.testTag(ArrivalBannerTags.ALARM_SNOOZE),
                style = PaiButtonStyle.Text,
            )
            PaiButton(
                stringResource(R.string.notifications_alarm_stop),
                onStop,
                Modifier.testTag(ArrivalBannerTags.ALARM_STOP),
            )
        }
    }
    val strip =
        modifier
            .fillMaxWidth()
            .background(red.container)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
            .semantics { liveRegion = LiveRegionMode.Assertive }
            .testTag(ArrivalBannerTags.ALARM)
    if (isLargeText()) {
        Column(strip) {
            words(Modifier.padding(vertical = 8.dp))
            Box(Modifier.align(Alignment.End)) { buttons() }
        }
    } else {
        Row(strip, verticalAlignment = Alignment.CenterVertically) {
            words(Modifier.weight(1f))
            buttons()
        }
    }
}

/** One arrival: the kind's icon, its title, on a card under the bar. */
@Composable
fun ArrivalBanner(
    arrival: Arrival,
    channel: String?,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = kindStyle(channel)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .shadow(8.dp, PaiShapes.card)
            .clip(PaiShapes.card)
            .background(PaiColors.current.card)
            .pointerInput(arrival.id) {
                detectVerticalDragGestures { _, amount -> if (amount < -SWIPE_AWAY) onDismiss() }
            }.clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag(ArrivalBannerTags.BANNER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconSquare(style.icon, style.hue, size = 32.dp)
        Text(
            arrival.title.ifBlank { stringResource(R.string.notifications_arrival_untitled) },
            style = PaiType.row.written,
            color = PaiColors.current.on,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The upward movement of one event that counts as taking the banner away. */
private const val SWIPE_AWAY = 6f
