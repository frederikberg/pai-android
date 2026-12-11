package com.frederikberg.pai.push

import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage

/** Where a UnifiedPush distributor delivers endpoints and messages. Ignores everything it is handed. */
class PaiPushService : PushService() {
    override fun onNewEndpoint(
        endpoint: PushEndpoint,
        instance: String,
    ) = Unit

    override fun onMessage(
        message: PushMessage,
        instance: String,
    ) = Unit

    override fun onRegistrationFailed(
        reason: FailedReason,
        instance: String,
    ) = Unit

    override fun onUnregistered(instance: String) = Unit
}
