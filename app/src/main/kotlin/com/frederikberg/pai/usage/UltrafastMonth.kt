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
import com.frederikberg.pai.kit.usage.LITTLE_LEFT
import com.frederikberg.pai.kit.usage.ultrafastAllowance

/**
 * What a guest should know of the month in the ultra-fast [session], in a few words for the conversation's bar: nothing
 * while there is plenty left (Usage has the number), and nothing for every other session and person. Read when the session opens and again whenever a reply ends.
 */
@Composable
fun ultrafastMonth(
    graph: AppGraph,
    connection: Connection,
    session: Session,
    running: Boolean,
): String? {
    val capabilities by connection.me.capabilities.collectAsState()
    if (session.kind != SessionKind.Ultrafast || capabilities.role == null || capabilities.isOwner) return null
    val store = remember(graph, connection) { graph.usageStore(connection) }
    val state by store.state.collectAsState()
    LaunchedEffect(store, running) { if (!running) store.loadCredit() }
    val context = LocalContext.current
    return monthSentence(context, state.credit)
}

/** The bar's words for a guest's month: none while there is plenty left, since Usage has the number. */
fun monthSentence(
    context: Context,
    credit: GuestCredit?,
): String? =
    ultrafastAllowance(credit)
        ?.takeIf { it.isUsedUp || it.percentLeft <= LITTLE_LEFT }
        ?.let { usageSentence(context, it) }
