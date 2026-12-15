package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.PushDevicePatch
import com.frederikberg.pai.kit.net.ApiClient

/** The notification feed and this phone's push subscription. */
object NotificationsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "listNotifications" to { listNotifications(limit = 10) },
            "getNotificationSummary" to { getNotificationSummary() },
            "getNotification" to { getNotification("n1") },
            "markNotificationsRead" to { markNotificationsRead(ReadTarget.All()) },
            "markNotificationsUnread" to { markNotificationsUnread(listOf("n1")) },
            "getVapidKey" to { getVapidKey() },
            "ensureVapidKey" to { ensureVapidKey() },
            "createPushSubscription" to { createPushSubscription("https://push.example.com/x", "k", "a") },
            "listPushSubscriptions" to { listPushSubscriptions() },
            "deletePushSubscription" to { deletePushSubscription("p1") },
            "sendTestPush" to { sendTestPush() },
            "getPushRelay" to { getPushRelay() },
            "registerNativePush" to { registerNativePush("11111111-2222-4333-8444-555555555555", "t", "k") },
            "listPushDevices" to { listPushDevices() },
            "updatePushDevice" to { updatePushDevice("d1", PushDevicePatch(mutedChannels = emptyList())) },
            "getNotificationKinds" to { getNotificationKinds() },
            "reportPresence" to { reportPresence("c1", active = true) },
        )
}
