package com.frederikberg.pai.kit.fixtures

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Test

class FixtureInterceptorTest {
    private val interceptor = FixtureInterceptor(Fixtures.routes)
    private val client = OkHttpClient.Builder().addInterceptor(interceptor).build()

    private fun get(path: String) =
        client
            .newCall(
                Request.Builder().url("http://fixture.invalid$path").build(),
            ).execute()

    @Test
    fun aKnownRouteDecodesIntoItsContractModel() {
        val body = get("/api/me").use { it.body.string() }

        val me = ContractJson.decodeFromString(MeResponse.serializer(), body)

        assertEquals("Waltraud Pfennigsdorf", me.displayName)
    }

    @Test
    fun aSessionsAgentCountIsTheNumberOfSubagentsTheListHolds() {
        val body = get("/api/sessions").use { it.body.string() }

        val sessions = ContractJson.decodeFromString(ListSerializer(Session.serializer()), body)

        sessions.filter { it.kind == SessionKind.Conversation }.forEach { parent ->
            val subagents = sessions.count { it.kind == SessionKind.Subagent && it.parentSessionId == parent.id }
            assertEquals(parent.title, parent.activityCounts?.agents ?: 0, subagents)
        }
    }

    @Test
    fun anUnknownRouteIsA404WithAJsonBody() {
        get("/nope").use { response ->
            assertEquals(404, response.code)
            assertEquals("""{"detail":"Not Found"}""", response.body.string())
        }
    }

    @Test
    fun theQueryStringDoesNotChangeTheRoute() {
        get("/api/me?verbose=1").use { assertEquals(200, it.code) }

        assertEquals(listOf("GET /api/me"), interceptor.requests)
    }

    @Test
    fun aTemplateAnswersAnyIdAndAnExactRouteWinsOverIt() {
        val templated =
            FixtureInterceptor(
                routes = mapOf("GET /api/session/s1/messages" to "exact"),
                patterns =
                    mapOf(
                        "GET /api/session/{id}/{what}" to "loose",
                        "GET /api/session/{id}/messages" to "templated",
                    ),
            )
        val client = OkHttpClient.Builder().addInterceptor(templated).build()

        assertEquals("exact", client.body("/api/session/s1/messages"))
        assertEquals("templated", client.body("/api/session/s2/messages?tail=true"))
        assertEquals("loose", client.body("/api/session/s2/stream"))
        assertEquals("""{"detail":"Not Found"}""", client.body("/api/session/s2/messages/find"))
    }

    private fun OkHttpClient.body(path: String): String =
        newCall(Request.Builder().url("http://fixture.invalid$path").build()).execute().use { it.body.string() }
}
