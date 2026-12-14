package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.LocationPointReport
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** What the Alarm and Weather calls put on the wire; the server refuses a source it does not know with a 422. */
class PlacesApiTest {
    private val recorder = RecordingApi()

    private fun bodyOf(request: Request): JsonObject {
        val buffer = Buffer()
        request.body!!.writeTo(buffer)
        return ContractJson.parseToJsonElement(buffer.readUtf8()).jsonObject
    }

    @Test
    fun anAlarmIsCreatedWithAnOffsetTimeAndASourceTheServerAccepts() {
        val request = recorder.call { createAlarm("2026-12-12T06:30:00+00:00", "Wake up") }
        val body = bodyOf(request)

        assertEquals("POST", request.method)
        assertEquals("2026-12-12T06:30:00+00:00", body["fire_at"]!!.jsonPrimitive.content)
        assertEquals("Wake up", body["name"]!!.jsonPrimitive.content)
        assertEquals(CLIENT_SOURCE, body["source"]!!.jsonPrimitive.content)
    }

    @Test
    fun aBlankAlarmNameIsLeftOutSoTheServerNamesIt() {
        val body = bodyOf(recorder.call { createAlarm("2026-12-12T06:30:00+00:00", "  ") })

        assertFalse("name" in body)
    }

    @Test
    fun aPositionIsReportedAsOnePointOfTheGuestsRoute() {
        val request =
            recorder.call {
                postLocationPoints(listOf(LocationPointReport(50.7, 6.1, 1500, "2026-12-11T08:00:00+00:00")))
            }
        val body = bodyOf(request)

        assertEquals("/api/location/points", request.url.encodedPath)
        assertEquals(CLIENT_SOURCE, body["source"]!!.jsonPrimitive.content)
        assertEquals(1, body["points"]!!.jsonArray.size)
        assertFalse("a plain fix names no kind", "kind" in body["points"]!!.jsonArray[0].jsonObject)
    }

    @Test
    fun pickingNoDeviceWritesAnExplicitNullAndPickingOneWritesItsId() {
        val noneRequest = recorder.call { setLocationSignInId(null) }
        val none = bodyOf(noneRequest)
        val one = bodyOf(recorder.call { setLocationSignInId("s1") })

        assertEquals("/api/settings/person", noneRequest.url.encodedPath)
        assertEquals(JsonNull, none["location_sign_in_id"])
        assertEquals("s1", one["location_sign_in_id"]!!.jsonPrimitive.content)
    }
}
