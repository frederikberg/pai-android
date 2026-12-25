package com.frederikberg.pai.kit.fixtures

import com.frederikberg.pai.contract.ContractJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Turns maps, lists and plain values into the JSON the fixtures answer with. */
internal fun json(value: Any?): JsonElement =
    when (value) {
        null -> JsonNull
        is JsonElement -> value
        is String -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(value.entries.associate { it.key.toString() to json(it.value) })
        is Iterable<*> -> JsonArray(value.map(::json))
        else -> error("no JSON form for ${value::class}")
    }

internal fun obj(vararg pairs: Pair<String, Any?>): JsonObject = json(linkedMapOf(*pairs)) as JsonObject

internal fun JsonObject.with(vararg pairs: Pair<String, Any?>): JsonObject =
    JsonObject(this + pairs.associate { it.first to json(it.second) })

internal fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.flag(key: String): Boolean? = str(key)?.toBooleanStrictOrNull()

internal fun JsonObject.int(key: String): Int? = str(key)?.toIntOrNull()

internal fun JsonObject.objectAt(key: String): JsonObject? = this[key] as? JsonObject

internal fun JsonObject.listAt(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()

internal fun JsonObject.strings(key: String): List<String> =
    listAt(key).mapNotNull {
        (it as? JsonPrimitive)?.contentOrNull
    }

/** One request as a fixture reads it. [segments] is the path below `/api`. */
internal class FixtureCall(
    val method: String,
    val segments: List<String>,
    private val parameters: Map<String, String>,
    private val body: ByteArray,
    private val contentType: String?,
) {
    fun query(name: String): String? = parameters[name]

    /** The JSON object the request carries; empty when it carries none. */
    fun body(): JsonObject =
        runCatching { ContractJson.parseToJsonElement(body.decodeToString()) as JsonObject }
            .getOrDefault(JsonObject(emptyMap()))

    /** The text fields of a `multipart/form-data` request; the files' bytes are left out. */
    fun form(): Map<String, List<String>> {
        val boundary = contentType?.substringAfter("boundary=", "")?.trim('"').orEmpty()
        if (boundary.isEmpty()) return emptyMap()
        val fields = LinkedHashMap<String, MutableList<String>>()
        body.toString(Charsets.ISO_8859_1).split("--$boundary").forEach { part ->
            val head = part.substringBefore("\r\n\r\n")
            val name = NAME.find(head)?.groupValues?.get(1) ?: return@forEach
            val raw = part.substringAfter("\r\n\r\n").removeSuffix("\r\n")
            val value =
                if ("filename=" in head) {
                    FILENAME
                        .find(head)
                        ?.groupValues
                        ?.get(1)
                        .orEmpty()
                } else {
                    String(raw.toByteArray(Charsets.ISO_8859_1), Charsets.UTF_8)
                }
            fields.getOrPut(name) { mutableListOf() } += value
        }
        return fields
    }

    /** The values of the starred places of [template], segment by segment, or null if the path is another. */
    fun match(
        method: String,
        template: String,
    ): List<String>? {
        if (method != this.method) return null
        val parts = template.split('/')
        if (parts.size != segments.size) return null
        val found = ArrayList<String>()
        parts.forEachIndexed { index, part ->
            if (part == "*") {
                found += segments[index]
            } else if (part != segments[index]) {
                return null
            }
        }
        return found
    }

    private companion object {
        val NAME = Regex("\\bname=\"([^\"]*)\"")
        val FILENAME = Regex("\\bfilename=\"([^\"]*)\"")
    }
}

/** What a fixture answers. */
internal class FixtureAnswer(
    val body: ByteArray,
    val contentType: String = "application/json",
    val code: Int = 200,
    val headers: Map<String, String> = emptyMap(),
)

internal fun answer(
    value: Any?,
    code: Int = 200,
    headers: Map<String, String> = emptyMap(),
) = FixtureAnswer(json(value).toString().toByteArray(), code = code, headers = headers)

internal fun refusal(
    code: Int,
    detail: String,
) = answer(obj("detail" to detail), code)

internal fun binary(
    bytes: ByteArray,
    contentType: String,
    filename: String? = null,
) = FixtureAnswer(
    bytes,
    contentType,
    headers = filename?.let { mapOf("Content-Disposition" to "attachment; filename=\"$it\"") }.orEmpty(),
)

/**
 * Times relative to the run: the fixtures stay a week around today, whenever that is. Times of day are
 * in the clock's own zone and written with its offset, as the server writes instants.
 */
internal class FixtureTime(
    private val clock: Clock,
) {
    val today: LocalDate get() = LocalDate.now(clock)

    val zone: String get() = clock.zone.id

    private fun stamp(at: OffsetDateTime): String = at.withOffsetSameInstant(ZoneOffset.UTC).format(ISO)

    fun now(): String = stamp(OffsetDateTime.now(clock))

    /** [days] from today at [time] (`HH:mm`). */
    fun at(
        days: Long,
        time: String,
    ): String =
        stamp(
            LocalDateTime
                .of(today.plusDays(days), LocalTime.parse(time))
                .atZone(clock.zone)
                .toOffsetDateTime(),
        )

    /** [at], or a minute ago where that moment of today has not come yet. */
    fun past(
        days: Long,
        time: String,
    ): String = minOf(at(days, time), ago(1))

    fun ago(minutes: Long): String = stamp(OffsetDateTime.now(clock).minusMinutes(minutes))

    fun ahead(minutes: Long): String =
        stamp(OffsetDateTime.now(clock).plusMinutes(minutes).truncatedTo(ChronoUnit.MINUTES))

    fun day(days: Long): String = today.plusDays(days).toString()

    private companion object {
        val ISO: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")
    }
}

/** A numbered uuid: `uuid(0xc, 7)` is `…-0000000c0007`. Every fixture id is one, so a screenshot never moves. */
internal fun uuid(
    group: Int,
    number: Int,
): String = "00000000-0000-4000-8000-%08x%04x".format(group, number)
