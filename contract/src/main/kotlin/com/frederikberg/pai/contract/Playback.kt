package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** One cut of a reply, synthesised on demand; [durationMs] is exact once [ready], else the player uses [estMs]. */
@Serializable
data class PlaybackSegment(
    val index: Int,
    val chars: Int,
    @SerialName("est_ms") val estMs: Int,
    @SerialName("duration_ms") val durationMs: Int? = null,
    val ready: Boolean = false,
    /** Which engine made the stored file; null until someone has asked for the part. */
    val provider: String? = null,
)

/** This person's characters read aloud today against their daily ceiling. */
@Serializable
data class PlaybackUsage(
    @SerialName("chars_used") val charsUsed: Int,
    @SerialName("daily_char_cap") val dailyCharCap: Int? = null,
    @SerialName("resets_at") val resetsAt: String,
)

/** `GET /api/session/{id}/playback/{message_id}`: free, synthesises nothing. */
@Serializable
data class PlaybackManifest(
    @SerialName("message_id") val messageId: Long,
    @SerialName("voice_id") val voiceId: String? = null,
    val model: String,
    val segments: List<PlaybackSegment>,
    val usage: PlaybackUsage,
)

@Serializable
data class PlaybackVoiceChoice(
    @SerialName("voice_id") val voiceId: String,
    val name: String,
    /** BCP-47, like `de-DE`. */
    val language: String? = null,
    val gender: String? = null,
)

/** `GET /api/playback/voices`: what a person can pick from. */
@Serializable
data class PlaybackVoices(
    /** The read-aloud model the voices belong to. */
    val model: String,
    /** The model's voices in the person's language; empty while they cannot be read. */
    val voices: List<PlaybackVoiceChoice> = emptyList(),
    /** The voice of everyone who has not picked their own. */
    @SerialName("default_voice_id") val defaultVoiceId: String,
    /** The voice used while the owner has set no default. */
    @SerialName("builtin_voice_id") val builtinVoiceId: String,
)
