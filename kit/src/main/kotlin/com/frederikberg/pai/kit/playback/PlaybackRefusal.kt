package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.kit.net.ApiError

/**
 * A playback route refused. [message] is the server's sentence for the person; [code] names the refusal
 * (`playback_cap_reached`, `playback_not_configured`, ...) and is absent on a plain 404 or an answer
 * from the proxy in front of the server.
 */
class PlaybackRefusal(
    val status: Int,
    val code: String?,
    override val message: String,
) : Exception(message) {
    /** 404: the reply has nothing to read aloud. */
    val isNothingToRead: Boolean get() = status == 404

    /**
     * A refusal about one part alone (its voice failed on that text): the player skips the part and plays
     * on. Every other refusal is a limit the next part would meet too, so it stops.
     */
    val isPartFailure: Boolean get() = code == PART_FAILED

    companion object {
        const val PART_FAILED = "playback_synthesis_failed"

        /** What a part that failed earlier answers with when it is asked for again. */
        val unreadablePart =
            PlaybackRefusal(502, PART_FAILED, "This part could not be read aloud.")

        private val uncoded =
            mapOf(
                429 to "Too many requests at once. Try again in a moment.",
                502 to "Reading aloud is not reachable right now. Try again in a moment.",
                503 to "Reading aloud is not reachable right now. Try again in a moment.",
            )

        /** What a request's failure says to the person; other failures (no network, a bad answer) pass through as they are. */
        fun of(error: Throwable): Throwable =
            when {
                error is ApiError.Detail -> PlaybackRefusal(error.statusCode, error.code, error.detail)
                error is ApiError.Http && error.statusCode == 404 ->
                    PlaybackRefusal(404, null, "There is nothing to read aloud in this reply.")
                error is ApiError.Http && uncoded.containsKey(error.statusCode) ->
                    PlaybackRefusal(error.statusCode, null, uncoded.getValue(error.statusCode))
                else -> error
            }
    }
}
