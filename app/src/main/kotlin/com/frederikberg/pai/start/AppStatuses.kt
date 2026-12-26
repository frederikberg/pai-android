package com.frederikberg.pai.start

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.alarm.alarmStatus
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.nav.StatusTone
import com.frederikberg.pai.kit.nav.UsageLevel
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.stores.ServiceHealth
import com.frederikberg.pai.notifications.notificationsStatus
import com.frederikberg.pai.reports.reportsStatus
import com.frederikberg.pai.sessions.sessionsStatus
import com.frederikberg.pai.todos.todosStatus
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.WRITTEN_WORDS
import com.frederikberg.pai.usage.usageStatus
import com.frederikberg.pai.weather.weatherStatus
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** What the app [id] says under its name; the area behind it decides, in its own access file. */
fun AppGraph.appStatus(
    connection: Connection,
    id: String,
): AppStatus =
    when (id) {
        AppRegistry.SESSIONS -> sessionsStatus(connection)
        AppRegistry.TODOS -> todosStatus(connection)
        AppRegistry.NOTIFICATIONS -> notificationsStatus(connection)
        AppRegistry.ALARM -> alarmStatus(connection)
        AppRegistry.WEATHER -> weatherStatus(connection)
        AppRegistry.USAGE -> usageStatus(connection)
        AppRegistry.REPORTS -> reportsStatus(connection)
        else -> AppStatus.None
    }

/** Whether the assistant can answer, read at the start, after each reconnect and whenever the app comes to the front. */
fun AppGraph.serviceHealth(connection: Connection): ServiceHealth =
    connectionStores.get(connection, ServiceHealth::class) { scope ->
        ServiceHealth(connection.api).also { health ->
            scope.launch { lifecycle.inFront.filter { it }.collect { health.load() } }
            scope.launch { connection.healSignals().collect { health.load() } }
        }
    }

/** Keeps "1 late" together when the line wraps. */
private const val NO_BREAK = "\u00A0"

/** The line of an app in words, each part in its colour. */
@Composable
fun StatusLine.text(): AnnotatedString {
    val colors = PaiColors.current
    val context = LocalContext.current
    return buildAnnotatedString {
        parts.forEachIndexed { index, part ->
            if (index > 0) append(" · ")
            val color =
                when (part.tone) {
                    StatusTone.Plain -> colors.on2
                    StatusTone.Accent -> colors.accentText
                    StatusTone.Warn -> colors.amber.text
                    StatusTone.Late -> colors.red.text
                }
            val language = WRITTEN_WORDS.takeIf { part is StatusPart.Words }
            withStyle(SpanStyle(color = color, localeList = language)) {
                append(if (part is StatusPart.Words) part.text else part.words(context).replaceFirst(" ", NO_BREAK))
            }
        }
    }
}

private fun StatusPart.words(context: Context): String {
    val resources = context.resources
    return when (this) {
        is StatusPart.WaitingForAnswer -> resources.getQuantityString(R.plurals.start_waiting, count, count)
        is StatusPart.Words -> text
        is StatusPart.TodosToday ->
            if (count == 0) {
                resources.getString(R.string.start_nothing_today)
            } else {
                resources.getQuantityString(R.plurals.start_today, count, count)
            }
        is StatusPart.TodosLate -> resources.getString(R.string.start_late, count)
        is StatusPart.New -> resources.getString(R.string.start_new, count)
        is StatusPart.Unread -> resources.getString(R.string.start_unread, count)
        is StatusPart.At -> PaiTime.dayAndClock(context, time)
        is StatusPart.Degrees -> resources.getString(R.string.start_degrees, celsius)
        StatusPart.NoPlace -> resources.getString(R.string.start_no_place)
        is StatusPart.Usage ->
            resources.getString(
                when (level) {
                    UsageLevel.Plenty -> R.string.start_usage_plenty
                    UsageLevel.OnTrack -> R.string.start_usage_on_track
                    UsageLevel.Low -> R.string.start_usage_low
                    UsageLevel.UsedUp -> R.string.start_usage_used_up
                },
            )
    }
}
