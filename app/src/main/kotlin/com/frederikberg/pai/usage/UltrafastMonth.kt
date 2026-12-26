package com.frederikberg.pai.usage

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.usage.ultrafastAllowance

/**
 * What a guest should know of the month in the ultra-fast [session], for the conversation's bar: nothing before the
 * server's warning (Usage has the number), and nothing for every other session and person. Read when the session
 * opens and again whenever a reply ends.
 */
@Composable
fun ultrafastMonth(
    graph: AppGraph,
    connection: Connection,
    session: Session,
    running: Boolean,
): MonthSays? {
    val capabilities by connection.me.capabilities.collectAsState()
    if (session.kind != SessionKind.Ultrafast || capabilities.role == null || capabilities.isOwner) return null
    val store = remember(graph, connection) { graph.usageStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(store, running) { if (!running) store.loadCredit() }
    val context = LocalContext.current
    return monthSays(context, state.credit)
}

fun monthSays(
    context: Context,
    credit: GuestCredit?,
): MonthSays? =
    ultrafastAllowance(credit)
        ?.takeIf { it.isMuch }
        ?.let { MonthSays(usageSentence(context, it), it.level) }
