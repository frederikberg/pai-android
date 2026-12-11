package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * An [ApiClient] that records each request and fails it at the network, for tests of what a call
 * sends rather than what it does with an answer.
 */
class RecordingApi {
    private val sent = mutableListOf<Request>()

    val api =
        ApiClient(
            RequestFactory("https://pai.example.com", "Test phone") { AuthMode.None },
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    sent += chain.request()
                    throw IOException("recorded")
                }.build(),
        )

    /** The last request [block] sent. */
    fun call(block: suspend ApiClient.() -> Unit): Request {
        sent.clear()
        runCatching { runBlocking { api.block() } }
        return sent.last()
    }
}
