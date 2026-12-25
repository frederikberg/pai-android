package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.OpenItemsResponse
import com.frederikberg.pai.contract.SubagentControlsResponse
import com.frederikberg.pai.kit.api.RecordingApi
import com.frederikberg.pai.kit.api.SAMPLE_SESSION_ID
import com.frederikberg.pai.kit.api.dismissOpenItem
import com.frederikberg.pai.kit.api.getSessionOpenItems
import com.frederikberg.pai.kit.api.interruptSubagent
import com.frederikberg.pai.kit.api.pickOpenItem
import com.frederikberg.pai.kit.api.sendSubagentNudge
import com.frederikberg.pai.kit.api.transferOpenItem
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.kit.fixtures.OpenItemsFixtures
import okhttp3.Request
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class OpenItemsApiTest {
    private val recording = RecordingApi()

    private fun Request.bodyText() = Buffer().also { body?.writeTo(it) }.readUtf8()

    @Test
    fun aPickIsPutWithItsTextAndATakenBackPickIsPutAsAnExplicitNull() {
        val set = recording.call { pickOpenItem("i1", "yes") }
        assertEquals("PUT", set.method)
        assertEquals("/api/open-items/i1/pick", set.url.encodedPath)
        assertEquals("""{"pick":"yes"}""", set.bodyText())

        assertEquals("""{"pick":null}""", recording.call { pickOpenItem("i1", null) }.bodyText())
    }

    @Test
    fun aSessionsItemsAskForEveryStateOfThatOwner() {
        val request = recording.call { getSessionOpenItems(SAMPLE_SESSION_ID) }
        assertEquals("/api/open-items", request.url.encodedPath)
        assertEquals("all", request.url.queryParameter("state"))
        assertEquals(SAMPLE_SESSION_ID, request.url.queryParameter("owner"))
    }

    @Test
    fun aMoveNamesASessionOrTheSlot() {
        val toSession = recording.call { transferOpenItem("i1", TransferTarget.ToSession("s9")) }
        assertEquals("POST", toSession.method)
        assertEquals("/api/open-items/i1/transfer", toSession.url.encodedPath)
        assertEquals("""{"to":{"session_id":"s9"}}""", toSession.bodyText())
        assertEquals(
            """{"to":{"new":true}}""",
            recording.call { transferOpenItem("i1", TransferTarget.NewSession) }.bodyText(),
        )
    }

    @Test
    fun closingIsAPostWithoutABody() {
        val request = recording.call { dismissOpenItem("i1") }
        assertEquals("POST", request.method)
        assertEquals("/api/open-items/i1/dismiss", request.url.encodedPath)
    }

    @Test
    fun aMessageAndAnInterruptCarryTheirTextEvenWhenEmpty() {
        assertEquals(
            """{"text":"hello"}""",
            recording.call { sendSubagentNudge(SAMPLE_SESSION_ID, "hello") }.bodyText(),
        )
        val stop = recording.call { interruptSubagent(SAMPLE_SESSION_ID) }
        assertEquals("/api/session/$SAMPLE_SESSION_ID/subagent-interrupt", stop.url.encodedPath)
        assertEquals("""{"text":""}""", stop.bodyText())
    }

    @Test
    fun theFixtureAnswersDecodeAsTheModelsTheScreensReadThemAs() {
        val list =
            ContractJson.decodeFromString(
                OpenItemsResponse.serializer(),
                requireNotNull(OpenItemsFixtures.routes["GET /api/open-items"]),
            )
        assertEquals(listOf("D1", "S1", "D2"), list.items.map { it.label })
        assertEquals(
            Fixtures.SESSION_HOME,
            list.items
                .first()
                .owner.sessionId,
        )
        assertEquals("ICE 583 um 07:28", list.items.first().recommendation)

        val controls =
            ContractJson.decodeFromString(
                SubagentControlsResponse.serializer(),
                requireNotNull(
                    OpenItemsFixtures.patterns["GET /api/session/{id}/subagent-controls"],
                ),
            )
        assertEquals(true, controls.controls.canNudge)
        assertNotNull(controls.nudges.single().lands)
    }
}
