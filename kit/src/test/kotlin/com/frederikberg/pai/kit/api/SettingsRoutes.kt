package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** A person's settings, sign-ins and usage. */
object SettingsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "listSignIns" to { listSignIns() },
            "signOutCurrentSignIn" to { signOutCurrentSignIn() },
            "revokeSignIn" to { revokeSignIn("s1") },
            "signOutEverywhere" to { signOutEverywhere() },
            "getUsage" to { getUsage() },
        )
}
