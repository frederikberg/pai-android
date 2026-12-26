package com.frederikberg.pai.usage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.kit.composer.percentLeft
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.settings.parseIsoInstant
import com.frederikberg.pai.ui.kit.PaiTime
import java.time.ZoneId

/**
 * What a guest has left of the month in the ultra-fast [session], in a few words for the conversation's bar; null for
 * every other session and person. Read when the session opens and again whenever a reply ends.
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
    return state.credit
        ?.takeIf { it.enabled }
        ?.share
        ?.let { monthWords(it) }
}

@Composable
private fun monthWords(share: GuestCreditShare): String {
    // The server's month turns over in UTC.
    val refill = parseIsoInstant(share.resetsAt)?.atZone(ZoneId.of("UTC"))?.toLocalDate()
    val day = refill?.let { PaiTime.day(LocalContext.current, it) }.orEmpty()
    return when (share.state) {
        GuestCreditState.Paused -> stringResource(R.string.usage_credit_short_paused, day)
        GuestCreditState.Economy -> stringResource(R.string.usage_credit_short_economy, day)
        else -> stringResource(R.string.usage_credit_short, share.percentLeft)
    }
}
