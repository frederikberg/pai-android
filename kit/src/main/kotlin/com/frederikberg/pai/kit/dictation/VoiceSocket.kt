package com.frederikberg.pai.kit.dictation

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.util.concurrent.TimeUnit

/** What one voice socket connection delivers, in order; [Closed] is always last. */
sealed interface VoiceSocketEvent {
    data class Text(
        val text: String,
    ) : VoiceSocketEvent

    class Binary(
        val bytes: ByteArray,
    ) : VoiceSocketEvent

    data class Closed(
        val code: Int?,
        val reason: String,
    ) : VoiceSocketEvent
}

/** One connection to the voice socket. Sends queue until it is open; a send on a dead connection is dropped. */
interface VoiceSocket {
    val events: ReceiveChannel<VoiceSocketEvent>

    fun sendText(text: String)

    fun sendBinary(bytes: ByteArray)

    fun close(
        code: Int,
        reason: String,
    )
}

/** Opens a connection; a failure to connect arrives as [VoiceSocketEvent.Closed], never as an exception. */
fun interface VoiceSocketOpener {
    fun open(): VoiceSocket
}

/**
 * The OkHttp connection to [url] (`wss://…/api/voice/socket`). The socket authenticates inside its `hello`
 * frame, so the request carries no credential. Liveness is the server's ping and the uplink's watchdog,
 * not WebSocket pings.
 */
class OkHttpVoiceSocketOpener(
    httpClient: OkHttpClient,
    private val url: String,
) : VoiceSocketOpener {
    private val http = httpClient.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    override fun open(): VoiceSocket {
        val events = Channel<VoiceSocketEvent>(Channel.UNLIMITED)
        val socket =
            http.newWebSocket(
                Request.Builder().url(url).build(),
                object : WebSocketListener() {
                    override fun onMessage(
                        webSocket: WebSocket,
                        text: String,
                    ) {
                        events.trySend(VoiceSocketEvent.Text(text))
                    }

                    override fun onMessage(
                        webSocket: WebSocket,
                        bytes: ByteString,
                    ) {
                        events.trySend(VoiceSocketEvent.Binary(bytes.toByteArray()))
                    }

                    override fun onClosing(
                        webSocket: WebSocket,
                        code: Int,
                        reason: String,
                    ) {
                        webSocket.close(code, null)
                        events.trySend(VoiceSocketEvent.Closed(code, reason))
                        events.close()
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) {
                        events.trySend(VoiceSocketEvent.Closed(response?.code, t.message ?: t.javaClass.simpleName))
                        events.close()
                    }
                },
            )
        return object : VoiceSocket {
            override val events: ReceiveChannel<VoiceSocketEvent> = events

            override fun sendText(text: String) {
                socket.send(text)
            }

            override fun sendBinary(bytes: ByteArray) {
                socket.send(bytes.toByteString())
            }

            override fun close(
                code: Int,
                reason: String,
            ) {
                socket.close(code, reason)
                events.trySend(VoiceSocketEvent.Closed(code, reason))
                events.close()
            }
        }
    }

    companion object {
        /** The socket's address for a server reached at [serverUrl] (`https://host[/prefix]`). */
        fun socketUrl(serverUrl: String): String =
            serverUrl.trim().trimEnd('/').replaceFirst(Regex("^http", RegexOption.IGNORE_CASE), "ws") +
                "/api/voice/socket"
    }
}
