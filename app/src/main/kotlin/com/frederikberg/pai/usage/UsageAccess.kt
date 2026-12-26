package com.frederikberg.pai.usage

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.nav.UsageLevel
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.usage.UsageState
import com.frederikberg.pai.kit.usage.UsageStore
import kotlinx.coroutines.flow.map

/** The plan's usage of [connection]'s server, shared by the Usage app and every badge. */
fun AppGraph.usageStore(connection: Connection): UsageStore =
    connectionStores.get(connection, "usage") { UsageStore(connection.api) }

/** Home's line for Usage: the fullest window in words. */
fun AppGraph.usageStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.usage") { scope ->
        val store = usageStore(connection)
        DerivedStatus(
            scope,
            store.state.map { state ->
                usageLevel(state)?.let { StatusLine(StatusPart.Usage(it)) }
            },
            store::refresh,
        )
    }

/** A guest's own share when the server gives one, else the plan's windows. */
internal fun usageLevel(state: UsageState): UsageLevel? {
    val share = state.guest?.share
    val figures =
        if (share != null) listOf(share.percent to share.level) else state.rows.map { it.percent to it.level }
    if (figures.isEmpty()) return null
    return when {
        figures.any { it.first >= 100 } -> UsageLevel.UsedUp
        figures.any { it.second == UsagePaceLevel.Over || it.second == UsagePaceLevel.FarOver } -> UsageLevel.Low
        figures.any {
            it.second == UsagePaceLevel.SlightlyOver
        } ||
            figures.any { it.first >= HALF } -> UsageLevel.OnTrack
        else -> UsageLevel.Plenty
    }
}

private const val HALF = 50
