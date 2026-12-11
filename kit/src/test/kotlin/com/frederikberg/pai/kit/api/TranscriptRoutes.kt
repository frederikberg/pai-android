package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** One session's transcript. */
object TranscriptRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "listMessages" to { listMessages(SAMPLE_SESSION_ID, MessageWindow.Tail, 100) },
            "findMessages" to { findMessages(SAMPLE_SESSION_ID, text = "x") },
        )
}
