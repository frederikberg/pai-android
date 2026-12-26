package com.frederikberg.pai.feedback

import android.content.Context
import android.os.Build
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.BuildConfig
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.feedback.ReportStore
import com.frederikberg.pai.kit.feedback.SendOutcome
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.Route
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The reports of this sign-in: what waits is sent when the app starts and each time the account stream reconnects. */
fun AppGraph.reportStore(connection: Connection): ReportStore =
    connectionStores.get(connection, "feedback.reports") { scope ->
        ReportStore(scope, connection.api, filesStore(connection, "feedback")).also { store ->
            scope.launch { connection.healSignals().collect { store.flush() } }
        }
    }

/** Whether a report the person wrote is still on this phone: the dot on "Report a problem". */
fun AppGraph.reportWaiting(connection: Connection): StateFlow<Boolean> = reportStore(connection).waiting

/** What goes along with every report, and nothing else: "PAI 1.0.0 · Pixel 8a · Android 16". */
fun sentAlong(): String = "PAI ${BuildConfig.VERSION_NAME} · ${Build.MODEL} · Android ${Build.VERSION.RELEASE}"

/** Says what Send came to; a report that wants the person back offers the way to its page. */
internal fun AppGraph.announce(
    context: Context,
    outcome: SendOutcome,
    open: ((Route.ReportProblem) -> Unit)? = null,
) {
    val words =
        when (outcome) {
            SendOutcome.Sent -> R.string.feedback_sent
            SendOutcome.Kept -> R.string.feedback_kept
            SendOutcome.NeedsPerson -> R.string.feedback_not_sent
        }
    val action = open?.takeIf { outcome == SendOutcome.NeedsPerson }
    notices.show(
        context.getString(words),
        action?.let { context.getString(R.string.feedback_open) },
        action?.let { { it(Route.ReportProblem()) } },
    )
}
