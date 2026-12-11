package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Where `terminal/scroll` moves the capture: a page of scrollback at a time, or back to the tail. */
enum class TerminalScroll(
    val wire: String,
) {
    Up("up"),
    Down("down"),
    Live("live"),
}

/**
 * Types [data] into the session's pane exactly as a terminal would receive it. A trailing carriage
 * return is split off by the server and sent as a real Enter after the rest; [literal] sends the whole
 * payload as one write, which is how a line break reaches a prompt without submitting it.
 */
suspend fun ApiClient.sendTerminalInput(
    sessionId: String,
    data: String,
    literal: Boolean = false,
) {
    val body =
        buildJsonObject {
            put("data", data)
            if (literal) put("literal", true)
        }
    sendNoContent("/session/$sessionId/terminal/input", "POST", body = encode(JsonObject.serializer(), body))
}

/** Moves the capture anchor; the new frame arrives on the terminal stream, with `live` false while away from the tail. */
suspend fun ApiClient.sendTerminalScroll(
    sessionId: String,
    direction: TerminalScroll,
) {
    val body = buildJsonObject { put("direction", direction.wire) }
    sendNoContent("/session/$sessionId/terminal/scroll", "POST", body = encode(JsonObject.serializer(), body))
}
