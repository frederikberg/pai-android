package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** A session's terminal and reading replies aloud. */
object SessionToolsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "sendTerminalInput" to { sendTerminalInput(SAMPLE_SESSION_ID, "ls\r") },
            "sendTerminalScroll" to { sendTerminalScroll(SAMPLE_SESSION_ID, TerminalScroll.Up) },
        )
}
