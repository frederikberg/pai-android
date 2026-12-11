package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** Who is signed in. */
object CoreRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "getMe" to { getMe() },
        )
}
