package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.drafts.PickedFile
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.todos.putTodoBlob

/** Sending, drafts and starting a session. */
object ComposeRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "postMessage" to { postMessage("m1", "hi", sessionId = SAMPLE_SESSION_ID) },
            "startSession" to { startSession("hi") },
            "getSessionTypes" to { getSessionTypes() },
            "getSessionModels" to { getSessionModels() },
            "setSessionModel" to { setSessionModel(SAMPLE_SESSION_ID, "opus", "high") },
            "getSkillsOfSession" to { getSkillsOfSession(SAMPLE_SESSION_ID) },
            "getSkillsForNewSession" to { getSkillsForNewSession("home") },
            "browseFolders" to { browseFolders("/home") },
            "getFavoriteFolders" to { getFavoriteFolders() },
            "addFavoriteFolder" to { addFavoriteFolder("/home/a") },
            "removeFavoriteFolder" to { removeFavoriteFolder("/home/a") },
            "getClaudeAuth" to { getClaudeAuth() },
            "listDrafts" to { listDrafts() },
            "putDraft" to { putDraft(SAMPLE_SESSION_ID, "t", "dev") },
            "discardDraft" to { discardDraft(SAMPLE_SESSION_ID) },
            "addDraftAttachment" to { addDraftAttachment(SAMPLE_SESSION_ID, "a1", "p.png", "image/png", ByteArray(3)) },
            "removeDraftAttachment" to { removeDraftAttachment(SAMPLE_SESSION_ID, "a1") },
            "getDraftAttachmentBytes" to { getDraftAttachmentBytes(SAMPLE_SESSION_ID, "a1") },
            "putTodoBlob" to { putTodoBlob(PickedFile("p.png", "image/png", ByteArray(3))) },
        )
}
