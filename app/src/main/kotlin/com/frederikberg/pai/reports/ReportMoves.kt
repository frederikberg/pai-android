package com.frederikberg.pai.reports

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.goesAlong
import com.frederikberg.pai.composer.sayTakenOff
import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.kit.openitems.TransferTarget
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.launch

/**
 * Moves a report and says so with Undo, then has [after] read whatever shows it again. A report put into the next
 * new session is said by the bar it was moved from, so no line stands for that.
 */
fun AppGraph.moveReport(
    connection: Connection,
    report: DynamicReport,
    target: TransferTarget,
    sessionName: String?,
    after: suspend () -> Unit,
) {
    appScope.launch {
        val moved = goesAlong(connection).moveReport(report, target)
        after()
        val context = appContext
        val words =
            when (target) {
                is TransferTarget.ToSession -> context.getString(R.string.reports_moved_to, sessionName.orEmpty())
                TransferTarget.Nobody -> context.getString(R.string.reports_moved_nobody)
                TransferTarget.NewSession -> null
            }
        moved.refusal?.let { notices.show(it) }
        val undo = moved.undo
        if (moved.refusal == null && words != null) {
            val back: (() -> Unit)? =
                undo?.let {
                    {
                        appScope.launch {
                            it()?.let { why -> notices.show(why) }
                            after()
                        }
                        Unit
                    }
                }
            notices.show(words, undo?.let { context.getString(R.string.reports_undo) }, back)
        }
    }
}

/**
 * Archives a report or takes it out of the archive. An archived report goes along with no message; Undo puts it
 * back into the one it was in, with its answer lines.
 */
suspend fun AppGraph.archiveReport(
    connection: Connection,
    report: DynamicReport,
    archived: Boolean,
    write: suspend (Boolean) -> Boolean,
): (suspend () -> Unit)? {
    val taken = if (archived) goesAlong(connection).leaveForArchive(report) else null
    taken?.refusal?.let { sayTakenOff(taken) }
    if (!write(archived)) return null
    return {
        if (write(!archived)) taken?.undo?.invoke()?.let { notices.show(it) }
    }
}
