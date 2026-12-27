package com.frederikberg.pai.kit.fixtures

import kotlinx.serialization.json.JsonObject
import okio.Buffer
import okio.Source
import okio.Timeout
import java.io.IOException

/**
 * The live stream of the trip conversation in [FixtureScenario.Working]: a question, then the turn that
 * answers it entry by entry, [stepMs] apart, as an agent writes them (a thought, a call and its result
 * each on their own), then the answer and the turn's length. It stays open until the call is cancelled.
 */
internal class WorkingTurn(
    time: FixtureTime,
    private val stepMs: Long,
) {
    private val entries = SampleTalks.weather(time)

    fun stream(cancelled: () -> Boolean): Source =
        object : Source {
            private var next = 0

            override fun read(
                sink: Buffer,
                byteCount: Long,
            ): Long {
                if (next == 0) {
                    send(sink, "status", status("working"))
                } else {
                    pause(cancelled)
                    val entry = entries.getOrNull(next - 1)
                    when {
                        entry != null -> {
                            send(sink, "batch", obj("entries" to listOf(entry)), entry.str("id"))
                            // The turn is over with its last entry.
                            if (next == entries.size) send(sink, "status", status("done"))
                        }
                        else -> send(sink, "ping", null)
                    }
                }
                next++
                return sink.size
            }

            override fun timeout() = Timeout.NONE

            override fun close() = Unit
        }

    private fun pause(cancelled: () -> Boolean) {
        var left = stepMs
        while (left > 0) {
            if (cancelled()) throw IOException("Canceled")
            Thread.sleep(minOf(left, SLICE_MS))
            left -= SLICE_MS
        }
    }

    private fun send(
        sink: Buffer,
        event: String,
        data: JsonObject?,
        id: String? = null,
    ) {
        id?.let { sink.writeUtf8("id: $it\n") }
        sink.writeUtf8("event: $event\ndata: ${data ?: ""}\n\n")
    }

    private fun status(turn: String): JsonObject =
        obj(
            "status" to "active",
            "state" to "ready",
            "turn_state" to turn,
            "display_state" to turn,
            "model" to "sonnet",
        )

    private companion object {
        const val SLICE_MS = 100L
    }
}
