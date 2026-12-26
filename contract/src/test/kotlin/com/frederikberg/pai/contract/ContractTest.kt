package com.frederikberg.pai.contract

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.elementNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Holds every model to the vendored copy of the server's TypeScript API types: the serial names of a
 * model equal the fields of its interface, and the known values of every wire enum equal the
 * literals of its union. Models are registered per area ([ContractArea]); a model no area registers
 * is unchecked.
 */
class ContractTest {
    private val declarations = TypeScriptDeclarations(resource("types.ts"))

    /** Every area of the app; a new area is one line here and its own file. */
    private val areas: List<ContractArea> =
        listOf(
            CoreContract,
            SessionsContract,
            TranscriptContract,
            ComposeContract,
            NotificationsContract,
            SettingsContract,
            OpenItemsContract,
            SessionToolsContract,
            PlacesContract,
            ReportsContract,
        )

    private val models: Map<String, KSerializer<*>> = areas.flatMap { it.models.entries }.associate { it.toPair() }
    private val enums: Map<String, Set<String>> = areas.flatMap { it.enums.entries }.associate { it.toPair() }
    private val addsToBase: Set<String> = areas.flatMap { it.addsToBase }.toSet()
    private val undeclared: Map<String, Set<String>> = areas.flatMap { it.undeclared.entries }.associate { it.toPair() }

    @Test
    fun everyModelHasExactlyTheFieldsOfItsInterface() {
        models.forEach { (path, serializer) ->
            val expected =
                (if (path in addsToBase) interfaceAt(path).fields.keys else fieldsOf(path)) +
                    undeclared[path].orEmpty()
            assertEquals("fields of $path", expected, serializer.descriptor.elementNames.toSet())
        }
    }

    @Test
    fun aFieldTheDeclarationLacksIsNotListedOnceItNamesIt() {
        undeclared.forEach { (path, fields) ->
            assertEquals("declared after all: $path", emptySet<String>(), fields.intersect(fieldsOf(path)))
        }
    }

    @Test
    fun everyWireEnumKnowsExactlyTheLiteralsOfItsUnion() {
        enums.forEach { (path, known) ->
            val literals =
                if ('.' in path) {
                    val parts = path.split('.')
                    declarations.literalsOfField(parts.first(), parts.drop(1))
                } else {
                    declarations.unions[path]
                }
            assertEquals("values of $path", literals, known)
        }
    }

    @Test
    fun everyAreaListsExactlyTheDeclarationsItRegisters() {
        areas.forEach { area ->
            val listed = namesIn(area.file)
            val registered =
                area.models.keys
                    .filter { '.' !in it }
                    .toSet() + area.enums.keys.filter { '.' !in it }
            assertEquals("interfaces/${area.file}.txt against ${area::class.simpleName}", listed, registered)
        }
    }

    @Test
    fun noDeclarationIsRegisteredByTwoAreas() {
        val names = areas.flatMap { it.models.keys + it.enums.keys }
        val twice =
            names
                .groupBy { it }
                .filterValues { it.size > 1 }
                .keys
                .toList()
        assertEquals("registered twice", emptyList<String>(), twice)
        assertEquals("one area per file", areas.size, areas.map { it.file }.toSet().size)
    }

    @Test
    fun theVendoredFileHoldsExactlyTheDeclarationsTheAreasName() {
        val listed = areas.flatMap { namesIn(it.file) }.toSet()
        assertEquals("declarations in types.ts against interfaces/", listed, declarations.declarationNames)
    }

    @Test
    fun theDecoderToleratesWhatTheServerMayAdd() {
        val session =
            ContractJson.decodeFromString(
                Session.serializer(),
                """{"id":"s1","session_type":"home","status":"a-status-from-the-future","session_tokens":3,
                    "title":null,"a_field_nobody_knows":{"x":1},"display_state":"blinking"}""",
            )

        assertFalse(session.status.isKnown)
        assertEquals("a-status-from-the-future", session.status.raw)
        assertFalse(session.displayState!!.isKnown)
        assertEquals(3L, session.sessionTokens)
    }

    @Test
    fun aRoleThisAppDoesNotKnowStillDecodes() {
        val me =
            ContractJson.decodeFromString(
                MeResponse.serializer(),
                """{"identity":"x","role":"auditor","user_id":null,"display_name":null,
                    "allowed_session_ids":[],"namespaces":[]}""",
            )

        assertFalse(me.role.isKnown)
        assertEquals("auditor", me.role.raw)
    }

    @Test
    fun aTokenUsageWithFurtherCountersKeepsTheOnesItKnows() {
        val usage =
            ContractJson.decodeFromString(
                TokenUsage.serializer(),
                """{"input_tokens":5,"output_tokens":7,"service_tier":"standard","cache_read_input_tokens":2}""",
            )

        assertEquals(5L, usage.inputTokens)
        assertEquals(2L, usage.cacheReadInputTokens)
    }

    @Test
    fun theSnapshotRecordsTheCommitItWasTakenFrom() {
        assertTrue(resource("SYNCED_AT").trim().matches(Regex("[0-9a-f]{40}")))
    }

    private fun fieldsOf(path: String): Set<String> =
        if ('.' in path) interfaceAt(path).fields.keys else declarations.allFields(path)

    private fun interfaceAt(path: String): TsInterface {
        val parts = path.split('.')
        var current = declarations.interfaces.getValue(parts.first())
        parts.drop(1).forEach { current = current.nested.getValue(it) }
        return current
    }

    private fun namesIn(file: String): Set<String> =
        resource("interfaces/$file.txt").lines().filter { it.isNotBlank() }.toSet()

    private fun resource(name: String): String =
        checkNotNull(javaClass.getResourceAsStream("/api-contract/$name")) { "missing test resource $name" }
            .bufferedReader()
            .use { it.readText() }
}
