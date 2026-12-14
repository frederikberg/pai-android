package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which client armed an alarm; a watch arms through its own key. */
@Serializable
@JvmInline
value class AlarmSource(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Web = AlarmSource("web")
        val Ios = AlarmSource("ios")
        val Android = AlarmSource("android")
        val Watch = AlarmSource("watch")
        val known: Set<String> = setOf(Web, Ios, Android, Watch).map { it.raw }.toSet()
    }
}

/** One armed alarm. [fireAt] is an ISO 8601 instant. */
@Serializable
data class Alarm(
    val id: String,
    val name: String,
    @SerialName("fire_at") val fireAt: String,
    @SerialName("created_at") val createdAt: String,
    val source: AlarmSource,
)

/** One alarm ringing now: the server pushes until [endsAt] unless it is dismissed. */
@Serializable
data class RingingAlarm(
    val id: String,
    val name: String,
    @SerialName("fire_at") val fireAt: String,
    @SerialName("started_at") val startedAt: String,
    @SerialName("ends_at") val endsAt: String,
)

/** `GET /api/alarm`: the armed alarms by time, and what rings now. */
@Serializable
data class AlarmState(
    val alarms: List<Alarm>,
    val ringing: List<RingingAlarm>,
    @SerialName("server_time") val serverTime: String,
)

/**
 * `POST /api/alarm`. [fireAt] carries an offset (the server reads no local time) and lies in the
 * future, at most seven days ahead; an empty or missing [name] becomes "Alarm". [source] is a
 * plain string because the server accepts only `web` and `ios` here, a narrower set than
 * [AlarmSource].
 */
@Serializable
data class AlarmCreate(
    @SerialName("fire_at") val fireAt: String,
    val name: String? = null,
    val source: String,
)
