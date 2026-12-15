package com.frederikberg.pai.kit.live

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.SseNotificationEvent
import com.frederikberg.pai.contract.SseNotificationReadEvent
import com.frederikberg.pai.contract.UnreadByChannel
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * One record of the account-wide stream, decoded. The stream carries no history: a client reads the
 * feed and the session list over REST when it connects and uses the stream only for what follows.
 */
sealed interface NotificationEvent {
    /** The session list changed; the client runs its incremental sync (`GET /api/sessions?since=`). The event carries nothing. */
    data object SessionsChanged : NotificationEvent

    /** A new feed row, with the unread count after it and whether the person is using a client right now. */
    data class Notification(
        val event: SseNotificationEvent,
    ) : NotificationEvent

    /** Read state changed somewhere; [unread] is the count now, [unreadByChannel] the same per notification kind when the server says. */
    data class Read(
        val unread: Int,
        val unreadByChannel: UnreadByChannel? = null,
    ) : NotificationEvent

    /**
     * Every other event, by its name, with its body as sent: today `alarm`, `decisions` and `reports`
     * (something of that app changed; read it again) and the owner's own `desktop_open` and
     * `secret_pregrant`, all with an empty body. A store filters by [name]; an event a newer server
     * adds arrives here too, so nobody has to edit this type to listen for one.
     */
    data class Signal(
        val name: String,
        val data: String = "",
    ) : NotificationEvent

    data class Undecodable(
        val name: String,
        val reason: String,
    ) : NotificationEvent

    companion object {
        fun from(
            record: SseRecord,
            json: Json = ContractJson,
        ): NotificationEvent =
            try {
                when (record.name) {
                    "sessions" -> SessionsChanged
                    "notification" ->
                        Notification(
                            json.decodeFromString(SseNotificationEvent.serializer(), record.data),
                        )
                    "read" ->
                        readOf(json.parseToJsonElement(record.data).jsonObject, json)
                            ?: Undecodable(record.name, "no unread count")
                    else -> Signal(record.name, record.data)
                }
            } catch (e: SerializationException) {
                Undecodable(record.name, e.message.orEmpty())
            } catch (e: IllegalArgumentException) {
                Undecodable(record.name, e.message.orEmpty())
            }

        private fun readOf(
            body: JsonObject,
            json: Json,
        ): Read? {
            val event = json.decodeFromJsonElement(SseNotificationReadEvent.serializer(), body)
            return if (body["unread"] == null) null else Read(event.unread, event.unreadByChannel)
        }
    }
}
