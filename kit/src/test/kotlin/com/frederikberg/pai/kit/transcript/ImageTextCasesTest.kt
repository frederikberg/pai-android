package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.contract.ImageTextState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `image-text-cases.json` is the server's shared case table with the directory above `.claude` in its example paths renamed:
 * what the server composes for a message that carries pictures as text, and what a client must read back from it.
 */
class ImageTextCasesTest {
    private val table: JsonObject =
        Json
            .parseToJsonElement(
                checkNotNull(javaClass.getResourceAsStream("/image-text-cases.json")) { "missing case table" }
                    .bufferedReader()
                    .readText(),
            ).jsonObject

    private fun readings(texts: JsonObject): Map<String, ImageText> =
        texts.mapValues { (_, reading) ->
            ImageText(
                ImageTextState(
                    reading.jsonObject
                        .getValue("state")
                        .jsonPrimitive.content,
                ),
                reading.jsonObject
                    .getValue("text")
                    .jsonPrimitive.content,
            )
        }

    private fun check(
        name: String,
        case: JsonObject,
        text: String,
    ) {
        val parsed = AttachmentPaths.extract(case.getValue("content").jsonPrimitive.content)
        assertEquals("$name: text", text, parsed.text)
        assertEquals(
            "$name: paths",
            case.getValue("paths").jsonArray.map { it.jsonPrimitive.content },
            parsed.paths,
        )
        assertEquals("$name: readings", readings(case.getValue("texts").jsonObject), parsed.imageTexts)
    }

    @Test
    fun everyComposedMessageParsesBackToItsTypedTextPathsAndReadings() {
        val cases: JsonArray = table.getValue("cases").jsonArray
        assertTrue("the case table looks truncated", cases.size >= 7)
        cases.forEach {
            val case = it.jsonObject
            check(case.getValue("name").jsonPrimitive.content, case, case.getValue("text").jsonPrimitive.content)
        }
    }

    @Test
    fun contentNoServerComposesIsReadAsGiven() {
        table.getValue("parse_only").jsonArray.forEach {
            val case = it.jsonObject
            check(case.getValue("name").jsonPrimitive.content, case, case.getValue("text").jsonPrimitive.content)
        }
    }

    @Test
    fun theTranscriptRowCarriesWhatBecameOfEachPicture() {
        val case = table.getValue("cases").jsonArray[3].jsonObject
        val parsed = AttachmentPaths.extract(case.getValue("content").jsonPrimitive.content)

        val refs = parsed.paths.map { AttachmentPaths.ref(it, parsed.imageTexts[it]) }

        assertEquals(listOf(ImageTextState.Empty, ImageTextState.Failed), refs.map { it.reading?.state })
    }
}
