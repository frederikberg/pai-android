package com.frederikberg.pai.feedback

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.BuildConfig
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.feedback.LeftBehind
import com.frederikberg.pai.kit.feedback.Report
import com.frederikberg.pai.kit.feedback.ReportStore
import com.frederikberg.pai.kit.feedback.SendOutcome
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.ui.Notice
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

/** The reports of this sign-in: what waits is sent when the app starts and each time the account stream reconnects. */
fun AppGraph.reportStore(connection: Connection): ReportStore =
    connectionStores.get(connection, "feedback.reports") { scope ->
        val old = SheetDrafts(prefs("transcript"))
        ReportStore(scope, connection.api, filesStore(connection, "feedback"), leftBehind = old).also { store ->
            scope.launch { connection.healSignals().collect { store.flush() } }
        }
    }

/** What the conversation's feedback sheet kept per session in the preferences, taken over into the draft. */
private class SheetDrafts(
    private val prefs: SharedPreferences,
) : LeftBehind {
    override fun read(): List<Report> =
        keys(TEXT).mapNotNull { key ->
            val session = key.removePrefix(TEXT)
            val text = prefs.getString(key, null)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Report(prefs.getString(ID + session, null) ?: UUID.randomUUID().toString(), text, sessionId = session)
        }

    override fun forget() = prefs.edit { (keys(TEXT) + keys(ID)).forEach(::remove) }

    private fun keys(prefix: String) =
        prefs.all.keys
            .filter { it.startsWith(prefix) }
            .sorted()

    private companion object {
        const val TEXT = "feedback:"
        const val ID = "feedback-id:"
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
        Notice(
            context.getString(words),
            action?.let { context.getString(R.string.feedback_open) },
            action?.let { { it(Route.ReportProblem()) } },
            lasting = true,
        ),
    )
}
