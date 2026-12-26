package com.frederikberg.pai.alarm

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.alarm.AlarmStore
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.kit.alarm.ApiAlarmRemote
import com.frederikberg.pai.kit.alarm.alarmSignals
import com.frederikberg.pai.kit.nav.AppStatus
import com.frederikberg.pai.kit.nav.DerivedStatus
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.map

/** The Alarm app's store of [connection]: its alarms and what rings. */
fun AppGraph.alarmStore(connection: Connection): AlarmStore =
    connectionStores.get(connection, "places.alarm") { scope ->
        AlarmStore(ApiAlarmRemote(connection.api), scope, connection.alarmSignals(), lifecycle.inFront)
    }

/** Home's line for Alarm: when the next one rings. */
fun AppGraph.alarmStatus(connection: Connection): AppStatus =
    connectionStores.get(connection, "status.alarm") { scope ->
        val store = alarmStore(connection)
        DerivedStatus(
            scope,
            store.state.map { state ->
                state.alarms.minOfOrNull { AlarmTime.parse(it.fireAt) }?.let { StatusLine(StatusPart.At(it)) }
            },
            store::refresh,
        )
    }
