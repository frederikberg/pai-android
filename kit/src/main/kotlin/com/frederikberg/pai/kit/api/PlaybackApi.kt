package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.PersonSettingValues
import com.frederikberg.pai.contract.PlaybackManifest
import com.frederikberg.pai.contract.PlaybackVoices
import com.frederikberg.pai.contract.SettingsResponse
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A reply's segments and today's characters. Free: nothing is synthesised. A 404 means nothing in the reply can be read aloud. */
suspend fun ApiClient.getPlaybackManifest(
    sessionId: String,
    messageId: Long,
): PlaybackManifest = send(PlaybackManifest.serializer(), "/session/$sessionId/playback/$messageId")

/**
 * One segment's mp3. The server synthesises it on this request when nobody ever asked for that text, so
 * the call can be refused: the ceiling, a voice that failed on this text, no key on the server.
 */
suspend fun ApiClient.fetchPlaybackSegment(
    sessionId: String,
    messageId: Long,
    index: Int,
): ByteArray = sendRaw("/session/$sessionId/playback/$messageId/segments/$index/audio").data

/** The voices of the read-aloud model in the person's languages, and the one everybody hears by default. */
suspend fun ApiClient.getPlaybackVoices(): PlaybackVoices = send(PlaybackVoices.serializer(), "/playback/voices")

/** A short mp3 of [voiceId] saying a demo sentence, made once and then served from the cache. */
suspend fun ApiClient.fetchVoiceSample(voiceId: String): ByteArray =
    sendRaw("/playback/voices/sample", listOf("voice_id" to voiceId)).data

/** The person's own voice and speed for reading aloud; the same on every device they sign in from. */
data class PlaybackPreferences(
    /** Null is the default voice, which follows the owner's choice. */
    val voiceId: String? = null,
    val speed: Double = 1.0,
)

@Serializable
private class PersonSettingsAnswer(
    val person: PersonSettingValues = PersonSettingValues(),
)

/** What the settings registry holds for reading aloud; a value the server leaves out stays at [PlaybackPreferences]'s default. */
suspend fun ApiClient.getPlaybackPreferences(): PlaybackPreferences {
    val response = send(SettingsResponse.serializer(), "/settings")
    return preferencesOf(ContractJson.decodeFromJsonElement(PersonSettingValues.serializer(), response.person))
}

/**
 * Changes the person's voice ([clearVoice] puts it back to the default) and/or speed; a key left out is
 * not sent. Answers what the server now holds.
 */
suspend fun ApiClient.patchPlaybackPreferences(
    voiceId: String? = null,
    clearVoice: Boolean = false,
    speed: Double? = null,
): PlaybackPreferences {
    val body: JsonObject =
        buildJsonObject {
            if (clearVoice) put("playback_voice_id", JsonNull) else voiceId?.let { put("playback_voice_id", it) }
            speed?.let { put("playback_speed", JsonPrimitive(it)) }
        }
    val answer =
        send(
            PersonSettingsAnswer.serializer(),
            "/settings/person",
            "PATCH",
            body = encode(JsonObject.serializer(), body),
        )
    return preferencesOf(answer.person)
}

private fun preferencesOf(values: PersonSettingValues) =
    PlaybackPreferences(values.playbackVoiceId, values.playbackSpeed ?: 1.0)
