package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.composer.getGuestCredit
import com.frederikberg.pai.kit.net.ApiClient

/** The session list and the actions on a session. */
object SessionsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "listSessions" to { listSessions(cursor = "c", limit = 50) },
            "sessionsChangedSince" to { sessionsChangedSince("2026-11-20T00:00:00+00:00") },
            "searchSessions" to { searchSessions("train") },
            "renameSession" to { renameSession(SAMPLE_SESSION_ID, "x") },
            "setSessionPinned" to { setSessionPinned(SAMPLE_SESSION_ID, true) },
            "setSessionTitleLocked" to { setSessionTitleLocked(SAMPLE_SESSION_ID, true) },
            "setSessionIdleTimeout" to { setSessionIdleTimeout(SAMPLE_SESSION_ID, 60) },
            "exportSessionSince" to { exportSessionSince(SAMPLE_SESSION_ID, "2026-11-20T00:00:00+00:00") },
            "getGuestCredit" to { getGuestCredit() },
            "compactAndCloseSession" to { compactAndCloseSession(SAMPLE_SESSION_ID) },
            "cancelSession" to { cancelSession(SAMPLE_SESSION_ID) },
            "withdrawPending" to { withdrawPending(SAMPLE_SESSION_ID, listOf("c1")) },
            "sendQueuedNow" to { sendQueuedNow(SAMPLE_SESSION_ID) },
            "moveToBackground" to { moveToBackground(SAMPLE_SESSION_ID) },
            "closeSession" to { closeSession(SAMPLE_SESSION_ID) },
            "resumeSession" to { resumeSession(SAMPLE_SESSION_ID) },
            "deleteSession" to { deleteSession(SAMPLE_SESSION_ID) },
            "answerBlocker" to { answerBlocker(SAMPLE_SESSION_ID, "1") },
        )
}
