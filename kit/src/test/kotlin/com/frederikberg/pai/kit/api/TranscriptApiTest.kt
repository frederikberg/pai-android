package com.frederikberg.pai.kit.api

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptApiTest {
    private val recorder = RecordingApi()

    private fun body(request: Request) = okio.Buffer().also { request.body!!.writeTo(it) }.readUtf8()

    @Test
    fun aReadPositionIsSentWithTheTypesTheServerRefusesAnythingElseFor() {
        val request = recorder.call { putReadPosition(SAMPLE_SESSION_ID, 42, -18, atBottom = true) }
        val sent = Json.decodeFromString(JsonObject.serializer(), body(request))

        assertEquals("PUT", request.method)
        assertEquals(JsonPrimitive(42), sent["message_id"])
        assertEquals(JsonPrimitive(-18), sent["offset_px"])
        assertEquals(JsonPrimitive(true), sent["at_bottom"])
    }

    @Test
    fun feedbackNamesItsSessionAndTheIdThatMakesARetryLandOnTheSameReport() {
        val request = recorder.call { postFeedback(SAMPLE_SESSION_ID, "Too slow", "f-1") }
        val sent = body(request)

        assertTrue(sent, "name=\"session_id\"\r\n\r\n$SAMPLE_SESSION_ID" in sent)
        assertTrue(sent, "name=\"client_message_id\"\r\n\r\nf-1" in sent)
        assertTrue(sent, "name=\"text\"\r\n\r\nToo slow" in sent)
    }
}
