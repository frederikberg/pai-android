package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.Alarm
import com.frederikberg.pai.contract.AlarmCreate
import com.frederikberg.pai.contract.AlarmState
import com.frederikberg.pai.kit.net.ApiClient

/**
 * What this client calls itself where the server names one of the clients it knows. The routes that
 * take a source accept only `web` and `ios`; `web` is the one that claims nothing an Android phone
 * does not do (a browser's report moves the stored position and nothing else).
 */
internal const val CLIENT_SOURCE = "web"

/** The armed alarms and what rings now. */
suspend fun ApiClient.getAlarms(): AlarmState = send(AlarmState.serializer(), "/alarm")

/** Arms an alarm for [fireAt] (an ISO 8601 instant with an offset); a blank [name] leaves the server's default. */
suspend fun ApiClient.createAlarm(
    fireAt: String,
    name: String?,
): Alarm =
    send(
        Alarm.serializer(),
        "/alarm",
        method = "POST",
        body = encode(AlarmCreate.serializer(), AlarmCreate(fireAt, name?.takeIf { it.isNotBlank() }, CLIENT_SOURCE)),
    )

/** Deletes an armed alarm; a ringing one stops. */
suspend fun ApiClient.deleteAlarm(id: String) = sendNoContent("/alarm/$id", "DELETE")

/** Stops every alarm of the caller that rings. Answers 204 also when nothing rings. */
suspend fun ApiClient.dismissRingingAlarms() = sendNoContent("/alarm/dismiss", "POST")
