package com.frederikberg.pai.kit.reports

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

/** A message the page posted to its host. */
sealed interface ReportPageMessage {
    /** The page's script runs and listens for `init`. */
    data object Ready : ReportPageMessage

    /** How far the reader scrolled, in the page's own pixels, and the furthest share (0 to 1) reached; null from a page that sends none. */
    data class Position(
        val y: Double,
        val progress: Double?,
    ) : ReportPageMessage

    /** An answer chosen on an open item, stored on it as its pick; null clears it. */
    data class Pick(
        val key: String,
        val answer: String?,
    ) : ReportPageMessage

    /** A thumb on a votable topic: -1, 1, or 0 to clear it. */
    data class Vote(
        val key: String,
        val value: Int,
    ) : ReportPageMessage

    /** Todo, Dismiss or Reopen on a decision or a suggestion; [note] is the text in its open Other field on a Todo. */
    data class Act(
        val key: String,
        val action: ReportItemAction,
        val note: String?,
    ) : ReportPageMessage

    /** The fingerprints of the page's blocks in reading order, for the change marks. */
    data class Blocks(
        val blocks: List<String>,
    ) : ReportPageMessage

    /** An arrow key pressed while the page had focus. */
    data class Nav(
        val direction: ReportNavDirection,
    ) : ReportPageMessage
}

/** Which way a page's `nav` asks to go: `prev` is the newer report, `next` the older one. */
enum class ReportNavDirection(
    val wire: String,
) {
    Prev("prev"),
    Next("next"),
}

/** What an item's `act` asks for. */
enum class ReportItemAction(
    val wire: String,
) {
    Todo("todo"),
    Dismiss("dismiss"),
    Reopen("reopen"),
}

/** One item's state as the page draws it (`ItemState` of the protocol). */
data class ReportItemState(
    /** `decision`, `act` or `topic`. */
    val kind: String,
    /** `open`, `answered`, `dismissed`, `todo`, `withdrawn`, `expired` or `moved`. */
    val state: String,
    /** `D7` or `S7`; null while the item has no owner to number it. */
    val label: String? = null,
    val answer: String? = null,
    /** The stored pick of an open item. */
    val pick: String? = null,
    val vote: Int = 0,
    /** Whether the owner's draft holds the item's line. */
    val inMessage: Boolean = false,
    val at: String? = null,
    /** The title of the session a moved item went to. */
    val movedTo: String? = null,
) {
    fun toJson(): JsonObject =
        buildJsonObject {
            put("kind", kind)
            put("state", state)
            put("label", label)
            put("answer", answer)
            put("pick", pick)
            put("vote", vote)
            put("in_message", inMessage)
            at?.let { put("at", it) }
            movedTo?.let { put("moved_to", it) }
        }
}

/**
 * The postMessage protocol between a report's page and the app: every message is a JSON object
 * `{protocol: "pai-report", version: 2, type, ...}`. The page is never trusted, so anything that is not a
 * well-formed message of this protocol parses to null, and nothing a page says sends a message: a pick is
 * stored on the item, and only the reader's own send carries it to a session.
 */
object ReportProtocol {
    const val NAME = "pai-report"
    const val VERSION = 2

    const val ANSWER_MAX = 4000
    const val BLOCKS_MAX = 2000
    const val BLOCK_MAX = 16
    private const val KEY_MAX = 120

    /** A message the page posted, or null when it is not a well-formed one of this protocol. */
    fun parse(json: String): ReportPageMessage? {
        val message =
            try {
                Json.parseToJsonElement(json) as? JsonObject
            } catch (error: SerializationException) {
                null
            } ?: return null
        if (message["protocol"].text() != NAME || message["version"].number() != VERSION.toDouble()) return null
        return when (message["type"].text()) {
            "ready" -> ReportPageMessage.Ready
            "position" -> {
                val y = message["y"].number()?.takeIf { it >= 0 } ?: return null
                ReportPageMessage.Position(y, message["progress"].number()?.takeIf { it in 0.0..1.0 })
            }
            "pick" -> {
                val key = key(message["key"]) ?: return null
                when (val answer = message["answer"]) {
                    null, JsonNull -> ReportPageMessage.Pick(key, null)
                    else -> {
                        val text = answer.text() ?: return null
                        if (text.isBlank() || text.codePointCount(0, text.length) > ANSWER_MAX) return null
                        ReportPageMessage.Pick(key, text)
                    }
                }
            }
            "vote" -> {
                val key = key(message["key"]) ?: return null
                val value = message["value"].number()?.takeIf { it == -1.0 || it == 0.0 || it == 1.0 } ?: return null
                ReportPageMessage.Vote(key, value.toInt())
            }
            "act" -> {
                val key = key(message["key"]) ?: return null
                val action = ReportItemAction.entries.firstOrNull { it.wire == message["action"].text() } ?: return null
                val note = message["note"].text()?.takeIf { it.codePointCount(0, it.length) <= ANSWER_MAX }
                ReportPageMessage.Act(key, action, note)
            }
            "blocks" -> {
                val values = (message["blocks"] as? JsonArray)?.takeIf { it.size <= BLOCKS_MAX } ?: return null
                val blocks =
                    values.map { value ->
                        value.text()?.takeIf { it.codePointCount(0, it.length) <= BLOCK_MAX }
                            ?: return null
                    }
                ReportPageMessage.Blocks(blocks)
            }
            "nav" ->
                ReportNavDirection.entries
                    .firstOrNull {
                        it.wire == message["direction"].text()
                    }?.let { ReportPageMessage.Nav(it) }
            else -> null
        }
    }

    /** The `init` the host answers each `ready` with: every item's state, the fingerprints of the last read, the position to return to. */
    fun initMessage(
        items: Map<String, ReportItemState>,
        seen: List<String>?,
        position: Double?,
    ): String =
        envelope("init") {
            put("items", itemsJson(items))
            put("seen", seen?.let { list -> JsonArray(list.map(::JsonPrimitive)) } ?: JsonNull)
            put("position", position?.let(::JsonPrimitive) ?: JsonNull)
        }

    /** Item states the page merges over what it holds: the answer to every `pick`, `vote` and `act` and to any other change. */
    fun itemsMessage(items: Map<String, ReportItemState>): String = envelope("items") { put("items", itemsJson(items)) }

    /** A tap on [key] the host could not carry out, and why. */
    fun failedMessage(
        key: String,
        text: String,
    ): String =
        envelope("failed") {
            put("key", key)
            put("text", text)
        }

    private fun itemsJson(items: Map<String, ReportItemState>): JsonObject =
        JsonObject(
            items.mapValues {
                it.value.toJson()
            },
        )

    private fun envelope(
        type: String,
        fill: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): String =
        buildJsonObject {
            put("protocol", NAME)
            put("version", VERSION)
            put("type", type)
            fill()
        }.toString()

    private fun key(element: JsonElement?): String? = element.text()?.takeIf { it.isNotEmpty() && it.length <= KEY_MAX }

    private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull
}
