package com.frederikberg.pai.push

import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.push.PushEndpointInfo
import com.frederikberg.pai.kit.push.PushReceipt
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage
import timber.log.Timber

/**
 * Where a UnifiedPush helper app delivers: a new endpoint to hand to the server, a decrypted Web Push
 * to show, or the news that the registration is gone. The process may have been started for just this
 * call, so everything goes through the app's long-lived graph.
 */
class PaiPushService : PushService() {
    private val graph get() = (application as PaiApp).currentGraph()

    override fun onNewEndpoint(
        endpoint: PushEndpoint,
        instance: String,
    ) {
        val controller = graph.push.unifiedPush ?: return
        // A temporary endpoint comes from a fallback helper app used while the chosen one is away.
        if (endpoint.temporary) return
        val keys = endpoint.pubKeySet
        if (keys == null) {
            controller.onRegistrationFailed(getString(R.string.notifications_push_no_keys))
            return
        }
        Timber.i("push endpoint received")
        graph.appScope.launch { controller.onNewEndpoint(PushEndpointInfo(endpoint.url, keys.pubKey, keys.auth)) }
    }

    override fun onMessage(
        message: PushMessage,
        instance: String,
    ) {
        val wiring = graph.push
        if (wiring.unifiedPush?.receives() != true) return
        Timber.i("push message received, decrypted=%s", message.decrypted)
        // Content that did not decrypt still says something arrived.
        val receipt = PushReceipt.of(message.content.takeIf { message.decrypted })
        runBlocking { withTimeoutOrNull(HANDLE_TIMEOUT_MS) { wiring.notifier.deliver(receipt, wiring::alarmsRinging) } }
    }

    override fun onRegistrationFailed(
        reason: FailedReason,
        instance: String,
    ) {
        Timber.w("push registration failed: %s", reason)
        graph.push.unifiedPush?.onRegistrationFailed(
            getString(
                when (reason) {
                    FailedReason.NETWORK -> R.string.notifications_push_failed_network
                    FailedReason.ACTION_REQUIRED -> R.string.notifications_push_failed_action_required
                    FailedReason.VAPID_REQUIRED -> R.string.notifications_push_failed_vapid
                    FailedReason.INTERNAL_ERROR -> R.string.notifications_push_failed_internal
                },
            ),
        )
    }

    override fun onUnregistered(instance: String) {
        val controller = graph.push.unifiedPush ?: return
        graph.appScope.launch { controller.onUnregistered() }
    }

    private companion object {
        const val HANDLE_TIMEOUT_MS = 8_000L
    }
}
