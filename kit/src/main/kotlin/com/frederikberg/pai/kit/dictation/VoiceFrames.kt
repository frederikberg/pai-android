package com.frederikberg.pai.kit.dictation

import com.frederikberg.pai.contract.ContractJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The frames of the server's voice socket (`GET /api/voice/socket`) that dictation uses: JSON text frames
 * for control, binary frames for audio. Audio goes up as 16 kHz mono PCM16, every position counts samples
 * from the take's first one.
 */
object VoiceFrames {
    /** What this client calls itself in `hello.transport`. */
    const val TRANSPORT = "android"

    /** The one rate the socket carries upwards. */
    const val UPLINK_HZ = 16_000

    /** A binary audio frame up: `[u32 seq][u32 sample_offset]` big-endian, then the samples little-endian. */
    fun packAudio(
        seq: Int,
        sampleOffset: Int,
        samples: ShortArray,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(8 + samples.size * 2)
        buffer.order(ByteOrder.BIG_ENDIAN).putInt(seq).putInt(sampleOffset)
        buffer.order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { buffer.putShort(it) }
        return buffer.array()
    }

    /** The `ref` of a binary frame down, which a `played` answers. */
    fun downlinkRef(frame: ByteArray): Long? =
        if (frame.size < 4) {
            null
        } else {
            ByteBuffer
                .wrap(frame, 0, 4)
                .order(ByteOrder.BIG_ENDIAN)
                .int
                .toLong() and 0xFFFF_FFFFL
        }

    /**
     * The first frame on every connection: a composer's dictation into [draftKey]. Takes are not stored for
     * this client, so the server answers with transcripts and keeps nothing.
     */
    fun hello(
        auth: String,
        draftKey: String,
        silenceGate: Boolean,
        resumeToken: String?,
        device: VoiceDevice?,
    ): String =
        text("hello") {
            put("transport", TRANSPORT)
            putJsonObject("caps") {
                put("audio_downlink", true)
                put("silence_gate", silenceGate)
            }
            put("auth", auth)
            resumeToken?.let { put("resume_token", it) }
            put("draft_key", draftKey)
            device?.let { put("device", it.json()) }
        }

    /** Opens the take [takeId], or closes it; a close carries how many samples were captured in all and what was withheld. */
    fun gate(
        open: Boolean,
        takeId: String,
        abandon: Boolean = false,
        capturedSamples: Int? = null,
        withheld: List<SampleRange> = emptyList(),
    ): String =
        text("gate") {
            put("open", open)
            put("reason", if (abandon) "abandon" else "button")
            put("take_id", takeId)
            capturedSamples?.let { put("captured_samples", it) }
            if (!open) put("withheld", rangesJson(withheld))
        }

    /** From [atSample] on, audio is withheld because it is quiet. */
    fun silence(atSample: Int): String = text("silence") { put("at_sample", atSample) }

    fun device(device: VoiceDevice): String = text("device") { device.fields().forEach { (k, v) -> put(k, v) } }

    fun played(ref: Long): String = text("played") { put("ref", ref) }

    fun pong(): String = text("pong") {}

    fun bye(reason: String): String = text("bye") { put("reason", reason) }

    /** One text frame down, or null for anything that is not a JSON object with a string `type`. */
    fun parse(frame: String): VoiceDown? {
        val obj = runCatching { ContractJson.parseToJsonElement(frame).jsonObject }.getOrNull() ?: return null
        return when (obj.string("type") ?: return null) {
            "ready" ->
                VoiceDown.Ready(
                    resumeToken = obj.string("resume_token").orEmpty(),
                    resumed = obj.bool("resumed") == true,
                    silenceAllowed = obj.bool("silence_allowed") == true,
                )
            "ack" -> obj.int("through_seq")?.let { VoiceDown.Ack(it) }
            "state" -> VoiceDown.State(obj.string("phase").orEmpty(), obj.bool("silence_allowed") == true)
            "notice" ->
                VoiceDown.Notice(
                    severity = obj.string("severity").orEmpty(),
                    code = obj.string("code").orEmpty(),
                    text = obj.string("text").orEmpty(),
                )
            "ping" -> VoiceDown.Ping
            "transcript" ->
                VoiceDown.Transcript(
                    takeId = obj.string("take_id"),
                    text = obj.string("text").orEmpty(),
                    isFinal = obj.bool("is_final") == true,
                    seq = obj.int("seq") ?: 0,
                    endSample = obj.int("end_sample"),
                )
            "take_done" ->
                VoiceDown.TakeDone(
                    takeId = obj.string("take_id"),
                    finalSeq = obj.int("final_seq") ?: -1,
                    ended = obj.string("ended").orEmpty(),
                )
            else -> VoiceDown.Other
        }
    }

    private fun text(
        type: String,
        fields: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): String =
        buildJsonObject {
            put("type", type)
            fields()
        }.toString()

    private fun rangesJson(ranges: List<SampleRange>): JsonArray =
        buildJsonArray {
            ranges.forEach {
                add(
                    buildJsonArray {
                        add(JsonPrimitive(it.start))
                        add(JsonPrimitive(it.end))
                    },
                )
            }
        }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)
            ?.takeIf {
                it.isString
            }?.contentOrNull

    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeUnless { it.isString }?.let { it.intOrNull ?: it.longOrNull?.toInt() }
}

/** Which phone and microphone a take is spoken through; metadata the server keeps beside a recording. */
data class VoiceDevice(
    val name: String,
    val mic: String?,
) {
    internal fun fields(): List<Pair<String, String?>> = listOf("name" to name, "mic" to mic)

    internal fun json(): JsonObject = buildJsonObject { fields().forEach { (k, v) -> put(k, v) } }
}

/** The text frames down that dictation acts on. */
sealed interface VoiceDown {
    data class Ready(
        val resumeToken: String,
        val resumed: Boolean,
        val silenceAllowed: Boolean,
    ) : VoiceDown

    data class Ack(
        val throughSeq: Int,
    ) : VoiceDown

    data class State(
        val phase: String,
        val silenceAllowed: Boolean,
    ) : VoiceDown

    data class Notice(
        val severity: String,
        val code: String,
        val text: String,
    ) : VoiceDown {
        companion object {
            /** The credential on `hello` was refused: reconnecting with it again cannot help. */
            const val AUTH_EXPIRED = "auth_expired"
        }
    }

    data object Ping : VoiceDown

    /** Words of the take: a partial replaces the previous partial; a final one is a committed segment ending at [endSample]. */
    data class Transcript(
        val takeId: String?,
        val text: String,
        val isFinal: Boolean,
        val seq: Int,
        val endSample: Int?,
    ) : VoiceDown

    /** Nothing more comes over the socket for [takeId]; [ended] says whether everything said is in. */
    data class TakeDone(
        val takeId: String?,
        val finalSeq: Int,
        val ended: String,
    ) : VoiceDown

    /** A frame dictation has no use for; never an error, so a newer server never wedges an older client. */
    data object Other : VoiceDown
}
