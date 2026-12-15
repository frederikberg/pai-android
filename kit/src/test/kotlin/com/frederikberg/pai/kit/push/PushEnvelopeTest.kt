package com.frederikberg.pai.kit.push

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class PushEnvelopeTest {
    private val vector =
        Json
            .parseToJsonElement(
                checkNotNull(javaClass.getResourceAsStream("/push_envelope_v1.json")).bufferedReader().readText(),
            ).jsonObject

    private fun field(name: String) = vector.getValue(name).jsonPrimitive.content

    private val key = Base64.getDecoder().decode(field("content_key_base64"))

    @Test
    fun opensWhatTheServerSealed() {
        val opened = PushEnvelope.open(field("blob"), key, field("installation_id"))

        assertEquals(field("plaintext"), opened.decodeToString())
    }

    @Test
    fun anInstallationIdInCapitalsStillOpens() {
        val opened = PushEnvelope.open(field("blob"), key, field("installation_id").uppercase())

        assertEquals(field("plaintext"), opened.decodeToString())
    }

    @Test(expected = PushEnvelopeException::class)
    fun aBlobSealedForAnotherPhoneDoesNotOpen() {
        PushEnvelope.open(field("blob"), key, "00000000-0000-4000-8000-000000000000")
    }
}
