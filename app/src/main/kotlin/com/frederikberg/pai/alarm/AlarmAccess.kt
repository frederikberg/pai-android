package com.frederikberg.pai.alarm

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.alarm.AlarmStore
import com.frederikberg.pai.kit.alarm.ApiAlarmRemote
import com.frederikberg.pai.kit.alarm.alarmSignals
import com.frederikberg.pai.kit.session.Connection

/** The Alarm app's store of [connection]: its alarms and what rings. */
fun AppGraph.alarmStore(connection: Connection): AlarmStore =
    connectionStores.get(connection, "places.alarm") { scope ->
        AlarmStore(ApiAlarmRemote(connection.api), scope, connection.alarmSignals(), lifecycle.inFront)
    }
