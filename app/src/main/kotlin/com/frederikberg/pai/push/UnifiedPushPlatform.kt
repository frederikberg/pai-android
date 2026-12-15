package com.frederikberg.pai.push

import android.content.Context
import com.frederikberg.pai.kit.push.PushPlatform
import org.unifiedpush.android.connector.UnifiedPush

/** The UnifiedPush connector behind the kit's [PushPlatform]: the helper app delivers, this app registers. */
class UnifiedPushPlatform(
    private val context: Context,
) : PushPlatform {
    override fun hasDistributor(): Boolean = UnifiedPush.getDistributors(context).isNotEmpty()

    override fun register(
        vapidPublicKey: String,
        label: String,
    ) = UnifiedPush.register(context, messageForDistributor = label, vapid = vapidPublicKey)

    override fun unregister() = UnifiedPush.unregister(context)
}
