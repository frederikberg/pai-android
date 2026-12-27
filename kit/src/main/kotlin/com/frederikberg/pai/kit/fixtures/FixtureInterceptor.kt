package com.frederikberg.pai.kit.fixtures

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.buffer

/**
 * Answers requests from canned JSON instead of the network, so a screen can be rendered and a
 * store exercised without a server. The same instance serves unit tests and the app's fixture mode.
 *
 * [routes] maps `"METHOD /path"` (no query string) to the response body. [patterns] answers the
 * routes [routes] does not name by a template in which a `{name}` segment stands for any one segment
 * (`"GET /api/session/{id}/messages"`); of several that match, the one with the fewest placeholders
 * wins. An unknown route answers 404 with a JSON body, which is what an unmocked request to the real
 * server looks like to a caller.
 *
 * With a [world], the routes it knows are answered from its memory instead, so writes are remembered
 * ([Fixtures.interceptor]).
 */
class FixtureInterceptor(
    private val routes: Map<String, String>,
    patterns: Map<String, String> = emptyMap(),
    private val world: FixtureWorld? = null,
) : Interceptor {
    private val templates: List<Pair<Regex, String>> =
        patterns.entries
            .sortedBy { (key, _) -> key.count { it == '{' } }
            .map { (key, body) ->
                val (method, path) = key.split(' ', limit = 2)
                val pattern =
                    path.split('/').joinToString("/") { if (it.startsWith("{")) "[^/]+" else Regex.escape(it) }
                Regex("${Regex.escape(method)} $pattern") to body
            }

    private val seen = mutableListOf<String>()

    /** Every `"METHOD /path"` this interceptor was asked for, oldest first. */
    val requests: List<String>
        get() = synchronized(seen) { seen.toList() }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val key = "${request.method} ${request.url.encodedPath}"
        synchronized(seen) { seen += key }

        world?.stream(call(request), chain.call()::isCanceled)?.let { source ->
            return response(request, 200).body(source.buffer().asResponseBody(EVENT_STREAM.toMediaType())).build()
        }
        val remembered = world?.answer(call(request))
        val canned = remembered ?: canned(key)
        val answer = canned ?: FixtureAnswer(NOT_FOUND_BODY.toByteArray(), code = 404)
        return response(request, answer.code)
            .apply { answer.headers.forEach { (name, value) -> header(name, value) } }
            .body(answer.body.toResponseBody(answer.contentType.toMediaType()))
            .build()
    }

    private fun response(
        request: Request,
        code: Int,
    ): Response.Builder =
        Response
            .Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code == 200) "OK" else "Error")

    private fun canned(key: String): FixtureAnswer? =
        (routes[key] ?: templates.firstOrNull { (pattern, _) -> pattern.matches(key) }?.second)
            ?.let { FixtureAnswer(it.toByteArray()) }

    private fun call(request: Request): FixtureCall {
        val body = request.body
        val buffer = Buffer()
        body?.writeTo(buffer)
        return FixtureCall(
            request.method,
            request.url.pathSegments.drop(1),
            request.url.queryParameterNames.associateWith { request.url.queryParameter(it).orEmpty() },
            buffer.readByteArray(),
            body?.contentType()?.toString(),
        )
    }

    private companion object {
        const val EVENT_STREAM = "text/event-stream"
        const val NOT_FOUND_BODY = """{"detail":"Not Found"}"""
    }
}
