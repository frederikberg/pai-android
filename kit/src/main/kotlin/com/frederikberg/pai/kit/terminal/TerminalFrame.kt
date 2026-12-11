package com.frederikberg.pai.kit.terminal

import com.frederikberg.pai.kit.live.SseRecord
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** One `frame` event of the terminal stream: a chunk of raw pane text and whether the view is at the tail. */
data class TerminalFrameChunk(
    val data: String,
    val live: Boolean,
) {
    companion object {
        /**
         * A body that is not the expected JSON is the chunk itself, and a `live` that is absent or not a
         * boolean means live: a "scrolled back" banner nothing can clear is worse than briefly claiming
         * to be live.
         */
        fun from(record: SseRecord): TerminalFrameChunk {
            val parsed = runCatching { Json.parseToJsonElement(record.data) }.getOrNull() as? JsonObject
            val data = (parsed?.get("data") as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (parsed == null || data == null) return TerminalFrameChunk(record.data, live = true)
            val live = (parsed["live"] as? JsonPrimitive)?.booleanOrNull ?: true
            return TerminalFrameChunk(data, live)
        }
    }
}

/**
 * Folds frame chunks into the current screen. The agent prepends [RESET_SEQUENCE] to every capture and
 * always sends the whole pane, so a chunk holding it replaces the buffer and one without is the
 * continuation of a snapshot already begun.
 */
object TerminalFrameFolder {
    /** Cursor home and erase screen, as the agent writes it before each capture. */
    const val RESET_SEQUENCE = "\u001B[H\u001B[2J"

    /** The last marker wins: a nested shell clearing its own screen can put one inside the capture, and only the final one starts the snapshot this chunk carries. */
    fun fold(
        previous: String,
        chunk: String,
    ): String {
        val at = chunk.lastIndexOf(RESET_SEQUENCE)
        return if (at >= 0) chunk.substring(at + RESET_SEQUENCE.length) else previous + chunk
    }
}
