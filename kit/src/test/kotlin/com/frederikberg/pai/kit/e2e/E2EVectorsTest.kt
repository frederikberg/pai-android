package com.frederikberg.pai.kit.e2e

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The server's test vectors (a byte-identical copy of pai-cloud's `shared/e2e-vectors.json`): every envelope
 * opens, every fixed-nonce envelope is reproduced byte for byte, every malformed one fails at its stage, and
 * every key text is read as the server reads it. The note fences are left out: this app has no notes.
 */
class E2EVectorsTest {
    private val vectors: JsonObject =
        Json
            .parseToJsonElement(
                checkNotNull(javaClass.getResourceAsStream("/e2e-vectors.json")).bufferedReader().readText(),
            ).jsonObject

    private fun JsonObject.text(name: String) = getValue(name).jsonPrimitive.content

    private fun cases(name: String) = vectors.getValue(name).jsonArray.map { it.jsonObject }

    private val spec = vectors.getValue("key").jsonObject
    private val secret = B64u.decode(spec.text("secret"))
    private val wrapped = spec.getValue("wrapped_private").jsonObject
    private val key = E2EKey.of(secret, spec.text("public_key"), wrapped.text("envelope"))

    @Test
    fun theKeyDerivesWhatTheServerDerives() {
        val derived = E2E.derive(secret)
        assertEquals(spec.text("kid"), derived.kid)
        assertArrayEquals(B64u.decode(spec.text("content_key")), derived.contentKey)
        assertEquals(spec.text("text"), E2E.keyText(secret))
        assertEquals(spec.text("kid"), key.kid)
        assertEquals(spec.text("private_d"), B64u.encode(P256.scalar(key.privateKey)))
        assertEquals(spec.text("public_key"), key.upload().publicKey)
        assertEquals(
            wrapped.text("envelope"),
            key.seal(wrapped.text("plaintext").encodeToByteArray(), B64u.decode(wrapped.text("nonce"))),
        )
    }

    @Test
    fun everySymmetricCaseOpensAndIsReproducedByteForByte() {
        val all = cases("symmetric")
        assertTrue(all.isNotEmpty())
        all.forEach { case ->
            val plaintext = case.text("plaintext").encodeToByteArray()
            assertArrayEquals(case.text("name"), plaintext, key.open(case.text("envelope")))
            assertEquals(case.text("name"), case.text("envelope"), key.seal(plaintext, B64u.decode(case.text("nonce"))))
        }
    }

    @Test
    fun everyPublicCaseOpensAndIsReproducedByteForByte() {
        val all = cases("public")
        assertTrue(all.isNotEmpty())
        all.forEach { case ->
            val name = case.text("name")
            val plaintext = case.text("plaintext").encodeToByteArray()
            assertArrayEquals(name, plaintext, key.open(case.text("envelope")))
            val ephemeral = P256.privateKey(B64u.decode(case.text("ephemeral_private")))
            val ephemeralPoint = B64u.decode(case.text("ephemeral_public"))
            val recipient = B64u.decode(spec.text("public_key"))
            val shared = P256.agree(ephemeral, P256.publicKey(recipient))
            assertEquals(name, case.text("shared_secret"), B64u.encode(shared))
            assertEquals(name, case.text("key"), B64u.encode(E2E.publicSealKey(shared, ephemeralPoint, recipient)))
            assertEquals(
                name,
                case.text("envelope"),
                E2E.sealPublic(
                    recipient,
                    key.kid,
                    plaintext,
                    ephemeral,
                    ephemeralPoint,
                    B64u.decode(case.text("nonce")),
                ),
            )
        }
    }

    @Test
    fun everyMalformedCaseFailsAtItsStage() {
        val all = cases("malformed")
        assertTrue(all.isNotEmpty())
        all.forEach { case ->
            val name = case.text("name")
            val envelope = case.text("envelope")
            when (case.text("fails")) {
                "parse" -> assertRefused(name) { Envelope.parse(envelope) }
                "open" -> {
                    Envelope.parse(envelope)
                    assertRefused(name) { key.open(envelope) }
                }
                else -> fail("$name: unknown stage")
            }
        }
    }

    @Test
    fun everyKeyTextReadsAsTheServerReadsIt() {
        val all = cases("key_texts")
        assertTrue(all.isNotEmpty())
        all.forEach { case ->
            val valid =
                case
                    .getValue("valid")
                    .jsonPrimitive.content
                    .toBoolean()
            val read = runCatching { E2E.secretFromText(case.text("text")) }
            assertEquals(case.text("name"), valid, read.isSuccess)
            if (valid) assertArrayEquals(secret, read.getOrThrow())
        }
    }

    @Test
    fun aTypedKeySaysWhatIsWrongWithIt() {
        fun problem(
            text: String,
        ) = (runCatching { E2E.secretFromText(text) }.exceptionOrNull() as InvalidKeyText).problem
        val text = spec.text("text")
        assertEquals(KeyTextProblem.NotAKey, problem("my password"))
        assertEquals(KeyTextProblem.Incomplete, problem(text.dropLast(5)))
        assertEquals(KeyTextProblem.WrongCharacter, problem(text.replace("HrH8", "HrH9")))
    }

    @Test
    fun aNewKeyOpensItsOwnUploadAndItsFieldsOnAnotherDevice() {
        val created = E2EKey.create()
        val upload = created.upload()
        val again = E2EKey.of(E2E.secretFromText(created.text), upload.publicKey, upload.wrappedPrivate)
        assertEquals(created.kid, again.kid)
        assertEquals("Geschenk für Oma 🎁", again.openField("title", created.sealField("title", "Geschenk für Oma 🎁")))
        val sealedToIt =
            E2E.sealPublic(
                B64u.decode(upload.publicKey),
                upload.kid,
                """{"text":"hi"}""".encodeToByteArray(),
            )
        assertEquals("hi", again.openField("text", sealedToIt))
    }

    @Test
    fun aWrappedKeyThatIsNotThePublicKeysHalfIsRefused() {
        val other = E2EKey.create().upload()
        assertRefused("another public key") { E2EKey.of(secret, other.publicKey, wrapped.text("envelope")) }
        assertRefused("another secret") {
            E2EKey.of(E2E.randomBytes(32), spec.text("public_key"), wrapped.text("envelope"))
        }
    }

    @Test
    fun aFieldThatDoesNotOpenReadsAsNothing() {
        val envelope = cases("symmetric").first().text("envelope")
        assertNotNull(key.openField("title", envelope))
        assertEquals(null, key.openField("body", envelope))
        assertEquals(null, E2EKey.create().openField("title", envelope))
        assertFalse(runCatching { E2EKey.create().open(envelope) }.isSuccess)
    }

    private fun assertRefused(
        name: String,
        block: () -> Unit,
    ) {
        val failure = runCatching(block).exceptionOrNull()
        assertTrue("$name: expected a refusal, got ${failure ?: "success"}", failure is InvalidEnvelope)
    }
}
