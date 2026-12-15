package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.NotificationSummary
import com.frederikberg.pai.contract.NotificationsReadResponse
import com.frederikberg.pai.contract.NotificationsResponse
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.api.ReadTarget
import com.frederikberg.pai.kit.api.ScheduledChoice
import com.frederikberg.pai.kit.api.getNotification
import com.frederikberg.pai.kit.api.getNotificationKinds
import com.frederikberg.pai.kit.api.getNotificationSummary
import com.frederikberg.pai.kit.api.listNotifications
import com.frederikberg.pai.kit.api.markNotificationsRead
import com.frederikberg.pai.kit.api.markNotificationsUnread
import com.frederikberg.pai.kit.net.ApiClient

/** What the store needs of the server; the tests stand in for it. Every call throws `ApiError` on failure. */
interface NotificationsRemote {
    suspend fun list(
        limit: Int,
        beforeId: String?,
        channel: String?,
        scheduled: ScheduledChoice?,
        unreadOnly: Boolean,
    ): NotificationsResponse

    suspend fun get(id: String): PaiNotification

    suspend fun summary(): NotificationSummary

    /** The kinds the caller has; the store draws a chip for each that has rows in the inbox. */
    suspend fun kinds(): List<NotificationKindInfo>

    suspend fun markRead(ids: List<String>)

    suspend fun markUnread(ids: List<String>)

    /** Every unread row the channel and scheduled choice cover, loaded or not. */
    suspend fun markAllRead(
        channel: String?,
        scheduled: ScheduledChoice?,
    ): NotificationsReadResponse
}

class ApiNotificationsRemote(
    private val api: ApiClient,
) : NotificationsRemote {
    override suspend fun list(
        limit: Int,
        beforeId: String?,
        channel: String?,
        scheduled: ScheduledChoice?,
        unreadOnly: Boolean,
    ) = api.listNotifications(limit, beforeId, channel, scheduled, unreadOnly)

    override suspend fun get(id: String) = api.getNotification(id)

    override suspend fun summary() = api.getNotificationSummary()

    override suspend fun kinds() = api.getNotificationKinds()

    override suspend fun markRead(ids: List<String>) {
        api.markNotificationsRead(ReadTarget.Ids(ids))
    }

    override suspend fun markUnread(ids: List<String>) {
        api.markNotificationsUnread(ids)
    }

    override suspend fun markAllRead(
        channel: String?,
        scheduled: ScheduledChoice?,
    ) = api.markNotificationsRead(ReadTarget.All(channel, scheduled))
}
