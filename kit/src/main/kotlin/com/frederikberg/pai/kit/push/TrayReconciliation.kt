package com.frederikberg.pai.kit.push

import com.frederikberg.pai.kit.api.getNotification
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException

/**
 * Which tray notifications are safe to take back because their feed row has since been read, anywhere.
 * The server does not tell a phone in the background when something is read, so the tray is
 * reconciled when the app comes to the front and when the stream reports a read. A row whose state
 * could not be confirmed stays: taking back a still-unread notification would hide it for good.
 */
object TrayReconciliation {
    private const val TAG_PREFIX = "pai-"

    /** The feed row a tray notification's tag names: the server tags each push `pai-<notification id>`. */
    fun notificationIdOf(
        tag: String?,
    ): String? = tag?.takeIf { it.startsWith(TAG_PREFIX) }?.removePrefix(TAG_PREFIX)?.takeIf { it.isNotEmpty() }

    suspend fun readAmong(
        api: ApiClient,
        notificationIds: Collection<String>,
    ): List<String> =
        notificationIds.distinct().filter { id ->
            try {
                api.getNotification(id).readAt != null
            } catch (e: CancellationException) {
                throw e
            } catch (_: ApiError) {
                false
            }
        }
}
