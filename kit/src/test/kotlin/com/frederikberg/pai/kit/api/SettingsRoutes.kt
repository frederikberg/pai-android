package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonObject

/** A person's settings, sign-ins and usage. */
object SettingsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "getSettings" to { getSettings() },
            "getHelp" to { getHelp() },
            "patchPersonSettings" to { patchPersonSettings(JsonObject(emptyMap())) },
            "listSignIns" to { listSignIns() },
            "signOutCurrentSignIn" to { signOutCurrentSignIn() },
            "revokeSignIn" to { revokeSignIn("s1") },
            "signOutEverywhere" to { signOutEverywhere() },
            "getUsage" to { getUsage() },
            "listWatchKeys" to { listWatchKeys() },
            "createWatchKey" to { createWatchKey("fenix") },
            "revokeWatchKey" to { revokeWatchKey("k1") },
        )
}
