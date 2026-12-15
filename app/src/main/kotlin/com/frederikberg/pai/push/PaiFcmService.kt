package com.frederikberg.pai.push

import com.frederikberg.pai.PaiApp
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

/**
 * Where Google's push service delivers: a new token for the relay's ticket to follow, or a sealed push
 * to open. The process may have been started for just this call, so everything goes through the app's
 * long-lived graph. A message is handled before this returns, which is the window the system grants.
 */
class PaiFcmService : FirebaseMessagingService() {
    private val push get() = (application as PaiApp).currentGraph().push

    override fun onNewToken(token: String) {
        val native = push.native ?: return
        Timber.i("push token renewed")
        (application as PaiApp).currentGraph().appScope.launch { native.onTokenChanged() }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val wiring = push
        val native = wiring.native ?: return
        val type = message.data[DATA_TYPE]
        Timber.i("push received, type=%s", type)
        val receipt = native.receive(type, message.data[DATA_BLOB])
        runBlocking { withTimeoutOrNull(HANDLE_TIMEOUT_MS) { wiring.notifier.deliver(receipt, wiring::alarmsRinging) } }
    }

    private companion object {
        const val DATA_TYPE = "type"
        const val DATA_BLOB = "b"

        /** Well inside the time Android gives a high-priority message before it may stop the process. */
        const val HANDLE_TIMEOUT_MS = 8_000L
    }
}
