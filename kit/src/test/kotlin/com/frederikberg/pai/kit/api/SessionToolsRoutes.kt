package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** A session's terminal, reading replies aloud and dictation. */
object SessionToolsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "sendTerminalInput" to { sendTerminalInput(SAMPLE_SESSION_ID, "ls\r") },
            "sendTerminalScroll" to { sendTerminalScroll(SAMPLE_SESSION_ID, TerminalScroll.Up) },
            "getPlaybackManifest" to { getPlaybackManifest(SAMPLE_SESSION_ID, 9054) },
            "fetchPlaybackSegment" to { fetchPlaybackSegment(SAMPLE_SESSION_ID, 9054, 0) },
            "getPlaybackVoices" to { getPlaybackVoices() },
            "fetchVoiceSample" to { fetchVoiceSample("de-DE-Chirp3-HD-Aoede") },
            "getPlaybackPreferences" to { getPlaybackPreferences() },
            "patchPlaybackPreferences" to { patchPlaybackPreferences(speed = 1.25) },
            "getVoiceTicket" to { getVoiceTicket() },
            "transcribeTakePiece" to { transcribeTakePiece("take-1", ByteArray(44), "said before") },
        )
}
