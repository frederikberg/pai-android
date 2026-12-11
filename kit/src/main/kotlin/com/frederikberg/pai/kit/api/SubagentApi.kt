package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.SubagentControlsResponse
import com.frederikberg.pai.contract.SubagentInterruptResponse
import com.frederikberg.pai.contract.SubagentNudgeResponse
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** What a viewer may do with one subagent and what became of the messages sent to it; shown as it is, never derived. */
suspend fun ApiClient.getSubagentControls(sessionId: String): SubagentControlsResponse =
    send(SubagentControlsResponse.serializer(), "/session/$sessionId/subagent-controls")

/** A message for a subagent, passed on through its conversation. */
suspend fun ApiClient.sendSubagentNudge(
    sessionId: String,
    text: String,
): SubagentNudgeResponse =
    send(
        SubagentNudgeResponse.serializer(),
        "/session/$sessionId/subagent-nudge",
        method = "POST",
        body = textBody(text),
    )

/** Stops exactly this subagent; [text], when not empty, rides along and resumes it. */
suspend fun ApiClient.interruptSubagent(
    sessionId: String,
    text: String = "",
): SubagentInterruptResponse =
    send(
        SubagentInterruptResponse.serializer(),
        "/session/$sessionId/subagent-interrupt",
        method = "POST",
        body = textBody(text),
    )

private fun ApiClient.textBody(text: String): ByteArray =
    encode(JsonObject.serializer(), JsonObject(mapOf("text" to JsonPrimitive(text))))
