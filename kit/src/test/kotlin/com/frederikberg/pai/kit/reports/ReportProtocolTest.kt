package com.frederikberg.pai.kit.reports

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportProtocolTest {
    private fun message(
        type: String,
        fields: String = "",
        version: String = "2",
        protocol: String = "\"pai-report\"",
    ) = """{"protocol":$protocol,"version":$version,"type":"$type"${if (fields.isEmpty()) "" else ",$fields"}}"""

    @Test
    fun `a page is never trusted - anything but a well-formed message of this protocol is nothing`() {
        val bad =
            listOf(
                "not json",
                "[]",
                message("ready", version = "1"),
                message("ready", version = "\"2\""),
                message("ready", protocol = "\"other\""),
                message("send", """"text":"hi""""),
                message("pick", """"answer":"yes""""),
                message("pick", """"key":"","answer":"yes""""),
                message("pick", """"key":"d","answer":"   """"),
                message("pick", """"key":"d","answer":${"\"" + "x".repeat(4001) + "\""}"""),
                message("pick", """"key":"d","answer":3"""),
                message("vote", """"key":"t","value":2"""),
                message("act", """"key":"d","action":"delete""""),
                message("position", """"y":-1"""),
                message("blocks", """"blocks":["${"a".repeat(17)}"]"""),
                message("nav", """"direction":"up""""),
            )
        bad.forEach { assertNull(it, ReportProtocol.parse(it)) }
    }

    @Test
    fun `every message a page may post is read`() {
        assertEquals(ReportPageMessage.Ready, ReportProtocol.parse(message("ready")))
        assertEquals(
            ReportPageMessage.Pick("d1", null),
            ReportProtocol.parse(message("pick", """"key":"d1","answer":null""")),
        )
        assertEquals(
            ReportPageMessage.Pick("d1", "Rows"),
            ReportProtocol.parse(message("pick", """"key":"d1","answer":"Rows"""")),
        )
        assertEquals(ReportPageMessage.Vote("t", -1), ReportProtocol.parse(message("vote", """"key":"t","value":-1""")))
        assertEquals(
            ReportPageMessage.Act("d1", ReportItemAction.Todo, "later"),
            ReportProtocol.parse(message("act", """"key":"d1","action":"todo","note":"later"""")),
        )
        assertEquals(
            ReportPageMessage.Position(120.5, 0.4),
            ReportProtocol.parse(message("position", """"y":120.5,"progress":0.4""")),
        )
        assertEquals(
            ReportPageMessage.Position(0.0, null),
            ReportProtocol.parse(message("position", """"y":0,"progress":3""")),
        )
        assertEquals(
            ReportPageMessage.Blocks(listOf("a", "b")),
            ReportProtocol.parse(message("blocks", """"blocks":["a","b"]""")),
        )
        assertEquals(
            ReportPageMessage.Nav(ReportNavDirection.Next),
            ReportProtocol.parse(message("nav", """"direction":"next"""")),
        )
    }

    @Test
    fun `the init the page gets names every item state, with the absent ones as null`() {
        val states = mapOf("d1" to ReportItemState("decision", "open", label = "D1", pick = "Rows", inMessage = true))
        val sent = Json.parseToJsonElement(ReportProtocol.initMessage(states, seen = null, position = 40.0)).jsonObject
        assertEquals("pai-report", sent["protocol"]!!.jsonPrimitive.content)
        assertEquals("2", sent["version"]!!.jsonPrimitive.content)
        assertEquals("init", sent["type"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, sent["seen"])
        val item = sent["items"]!!.jsonObject["d1"]!!.jsonObject
        assertEquals(JsonNull, item["answer"])
        assertEquals("true", item["in_message"]!!.jsonPrimitive.content)
        assertTrue("at is left out when there is none", "at" !in item)
    }

    @Test
    fun `the failed message names the item and the words`() {
        val sent = Json.parseToJsonElement(ReportProtocol.failedMessage("d1", "Not saved yet")) as JsonObject
        assertEquals("d1", sent["key"]!!.jsonPrimitive.content)
        assertNotNull(sent["text"])
    }
}
