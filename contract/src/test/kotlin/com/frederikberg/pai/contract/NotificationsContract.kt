package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer

/** The notification feed and how this phone is pushed. */
object NotificationsContract : ContractArea {
    override val file = "notifications"

    override val models: Map<String, KSerializer<*>> =
        mapOf(
            "NotificationSummary" to NotificationSummary.serializer(),
            "NotificationsResponse" to NotificationsResponse.serializer(),
            "PaiNotification" to PaiNotification.serializer(),
            "PaiNotification.alert" to NotificationAlert.serializer(),
            "PaiNotification.anchor" to NotificationAnchor.serializer(),
            "NotificationKindInfo" to NotificationKindInfo.serializer(),
            "NotificationsReadAllBody" to NotificationsReadAllBody.serializer(),
            "NotificationsReadResponse" to NotificationsReadResponse.serializer(),
            "PushDevice" to PushDevice.serializer(),
            "PushDevicePatch" to PushDevicePatch.serializer(),
            "PushDeviceSleep" to PushDeviceSleep.serializer(),
            "SseNotificationEvent" to SseNotificationEvent.serializer(),
            "SseNotificationReadEvent" to SseNotificationReadEvent.serializer(),
            "WebPushPayload" to WebPushPayload.serializer(),
            "WebPushSubscriptionCreated" to WebPushSubscriptionCreated.serializer(),
            "WebPushSubscriptionSummary" to WebPushSubscriptionSummary.serializer(),
            "WebPushTestResult" to WebPushTestResult.serializer(),
        )

    override val enums: Map<String, Set<String>> =
        mapOf(
            "NotificationKind" to NotificationKind.known,
            "PaiNotification.alert.transition" to AlertTransition.known,
            "PushDevice.kind" to PushDeviceKind.known,
        )
}
