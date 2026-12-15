package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.BrowseResult
import com.frederikberg.pai.contract.ClaudeAuth
import com.frederikberg.pai.contract.FolderFavorite
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.contract.SetSessionModelResponse
import com.frederikberg.pai.contract.SkillListing
import com.frederikberg.pai.contract.Usage
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The session types a new-session picker offers this caller. */
suspend fun ApiClient.getSessionTypes(): List<SessionType> =
    send(ListSerializer(SessionType.serializer()), "/session-types")

/** Every model alias with the effort levels it supports, and what a fast session launches with. */
suspend fun ApiClient.getSessionModels(): SessionModelsResponse =
    send(
        SessionModelsResponse.serializer(),
        "/session-models",
    )

/**
 * Switches one session's model (`POST /api/session/{id}/model`): in place when it runs, at its next
 * launch when it is closed. An API session also names [thinking]. A refusal carries the server's words.
 */
suspend fun ApiClient.setSessionModel(
    sessionId: String,
    model: String,
    thinking: String? = null,
): SetSessionModelResponse =
    send(
        SetSessionModelResponse.serializer(),
        "/session/$sessionId/model",
        method = "POST",
        body =
            encode(
                JsonObject.serializer(),
                buildJsonObject {
                    put("model", model)
                    if (thinking != null) put("thinking", thinking)
                },
            ),
    )

/** The skills of an existing session's environment. */
suspend fun ApiClient.getSkillsOfSession(sessionId: String): SkillListing =
    send(SkillListing.serializer(), "/skills", query = query("session_id" to sessionId))

/** The skills of the environment a new session would launch in. */
suspend fun ApiClient.getSkillsForNewSession(
    sessionType: String,
    workingDir: String? = null,
    agent: String? = null,
): SkillListing =
    send(
        SkillListing.serializer(),
        "/skills",
        query = query("session_type" to sessionType, "working_dir" to workingDir, "agent" to agent),
    )

/** The subfolders of [path] on the machine a new session would run on; empty starts where the server says. */
suspend fun ApiClient.browseFolders(path: String = ""): BrowseResult =
    send(BrowseResult.serializer(), "/browse", query = query("path" to path.ifEmpty { null }))

/** The caller's favourite folders, alphabetical by folder name. */
suspend fun ApiClient.getFavoriteFolders(): List<FolderFavorite> =
    send(ListSerializer(FolderFavorite.serializer()), "/favorites")

suspend fun ApiClient.addFavoriteFolder(path: String): FolderFavorite =
    send(
        FolderFavorite.serializer(),
        "/favorites",
        method = "POST",
        body = encode(JsonObject.serializer(), buildJsonObject { put("path", path) }),
    )

suspend fun ApiClient.removeFavoriteFolder(path: String) {
    send(
        JsonObject.serializer(),
        "/favorites",
        method = "DELETE",
        body = encode(JsonObject.serializer(), buildJsonObject { put("path", path) }),
    )
}

/** Whether the machine can start a Claude session at all, as its agent last reported. */
suspend fun ApiClient.getClaudeAuth(): ClaudeAuth = send(ClaudeAuth.serializer(), "/auth/claude")

/** Plan usage as the server last had it reported; every field is absent while unknown. */
suspend fun ApiClient.getUsage(): Usage = send(Usage.serializer(), "/usage")
