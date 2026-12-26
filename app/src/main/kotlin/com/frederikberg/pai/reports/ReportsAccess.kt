package com.frederikberg.pai.reports

import android.content.SharedPreferences
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.live.NotificationEvent
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.reports.ApiReportsRemote
import com.frederikberg.pai.kit.reports.ReportListSettings
import com.frederikberg.pai.kit.reports.ReportListStore
import com.frederikberg.pai.kit.reports.ReportListView
import com.frederikberg.pai.kit.reports.ReportPositions
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * The Reports list of [connection], kept for as long as the sign-in lasts: read again when the account
 * stream says reports changed and on every reconnect, so the rows a person left are the rows they return to.
 */
fun AppGraph.reportList(connection: Connection): ReportListStore =
    connectionStores.get(connection, ReportListStore::class) { scope ->
        val reportsChanged: Flow<Unit> =
            connection.streams.notifications.events
                .filterIsInstance<NotificationEvent.Signal>()
                .filter { it.name == "reports" }
                .map { }
        ReportListStore(
            remote = ApiReportsRemote(connection.api),
            scope = scope,
            settings = PreferencesReportListSettings(prefs(REPORTS_AREA)),
            refreshOn = merge(reportsChanged, connection.healSignals()),
        )
    }

private const val REPORTS_AREA = "reports"

/** The view and the types survive a restart in the app's own preferences file. */
private class PreferencesReportListSettings(
    private val preferences: SharedPreferences,
) : ReportListSettings {
    override var view: ReportListView
        get() = ReportListView.of(preferences.getString(VIEW, null))
        set(value) = preferences.edit().putString(VIEW, value.wire).apply()

    override var types: List<String>
        get() =
            preferences
                .getString(TYPES, null)
                ?.split(SEPARATOR)
                ?.filter { it.isNotEmpty() }
                .orEmpty()
        set(value) = preferences.edit().putString(TYPES, value.joinToString(SEPARATOR)).apply()

    private companion object {
        const val VIEW = "view"
        const val TYPES = "types"
        const val SEPARATOR = ","
    }
}

/** Where the reader was in each report of [connection], for as long as the sign-in lasts. */
fun AppGraph.reportPositions(connection: Connection): ReportPositions =
    connectionStores.get(connection, ReportPositions::class) { ReportPositions() }

/** Home's line for Reports: how many are unread. */
fun AppGraph.reportsStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.reports") { scope ->
        val store = reportList(connection)
        val lines =
            store.state.map { state ->
                state.facets
                    ?.unread
                    ?.takeIf { it > 0 }
                    ?.let { StatusLine(StatusPart.Unread(it)) }
            }
        DerivedStatus(scope, lines) { store.refresh() }
    }
