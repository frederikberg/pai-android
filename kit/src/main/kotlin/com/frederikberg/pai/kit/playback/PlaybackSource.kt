package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.contract.PlaybackManifest
import com.frederikberg.pai.kit.api.fetchPlaybackSegment
import com.frederikberg.pai.kit.api.getPlaybackManifest
import com.frederikberg.pai.kit.net.ApiClient
import kotlinx.coroutines.CancellationException

/** Where the engine gets a reply's manifest and segment files. Failures are [PlaybackRefusal]s or [com.frederikberg.pai.kit.net.ApiError]s. */
interface PlaybackSource {
    suspend fun manifest(
        sessionId: String,
        messageId: Long,
    ): PlaybackManifest

    suspend fun segment(
        sessionId: String,
        messageId: Long,
        index: Int,
    ): ByteArray
}

class ApiPlaybackSource(
    private val api: ApiClient,
) : PlaybackSource {
    override suspend fun manifest(
        sessionId: String,
        messageId: Long,
    ): PlaybackManifest = refusing { api.getPlaybackManifest(sessionId, messageId) }

    override suspend fun segment(
        sessionId: String,
        messageId: Long,
        index: Int,
    ): ByteArray = refusing { api.fetchPlaybackSegment(sessionId, messageId, index) }
}

internal suspend fun <T> refusing(block: suspend () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw PlaybackRefusal.of(e)
    }
