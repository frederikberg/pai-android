package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** One session's transcript. */
object TranscriptRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "listMessages" to { listMessages(SAMPLE_SESSION_ID, MessageWindow.Tail, 100) },
            "findMessages" to { findMessages(SAMPLE_SESSION_ID, text = "x") },
            "getSessionAttachment" to { getSessionAttachment(SAMPLE_SESSION_ID, "/tmp/a.png") },
            "putReadPosition" to { putReadPosition(SAMPLE_SESSION_ID, 1, 0, atBottom = false) },
            "forkSession clone" to { forkSession(SAMPLE_SESSION_ID, 1, ForkAction.Clone) },
            "forkSession reset" to { forkSession(SAMPLE_SESSION_ID, 1, ForkAction.Reset) },
            "postFeedback" to { postFeedback(SAMPLE_SESSION_ID, "x", "00000000-0000-4000-8000-000000000001") },
            "exportSession" to { exportSession(SAMPLE_SESSION_ID) },
        )
}
