package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.MultipartForm
import kotlinx.serialization.Serializable

@Serializable
private class VoiceTicket(
    val token: String,
)

@Serializable
private class TranscribedPiece(
    val text: String = "",
)

/**
 * A short-lived credential for the voice socket's `hello`. The socket's upgrade bypasses the proxy that
 * checks the bearer on every other route, so it takes this ticket, minted behind that check, instead.
 */
suspend fun ApiClient.getVoiceTicket(): String = send(VoiceTicket.serializer(), "/voice/auth-token").token

/**
 * The words in [wav], a stretch of the take [takeId] the socket never delivered, transcribed in one batch
 * request and stored nowhere. [previousText] is the end of what the take holds before it: words the piece
 * repeats at its start are dropped by the server.
 */
suspend fun ApiClient.transcribeTakePiece(
    takeId: String,
    wav: ByteArray,
    previousText: String? = null,
): String {
    val form =
        MultipartForm
            .Builder()
            .file("audio", "piece.wav", "audio/wav", wav)
            .apply { previousText?.takeIf { it.isNotBlank() }?.let { field("previous_text", it) } }
            .build()
    return send(
        TranscribedPiece.serializer(),
        "/voice/takes/$takeId/audio",
        "POST",
        body = form.bytes,
        contentType = form.contentType,
        timeoutMs = TRANSCRIBE_TIMEOUT_MS,
    ).text
}

/** A piece of up to a few minutes is transcribed in one request; it can take a while. */
private const val TRANSCRIBE_TIMEOUT_MS = 120_000L
