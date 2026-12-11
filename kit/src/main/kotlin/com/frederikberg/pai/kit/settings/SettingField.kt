package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.SettingKind
import com.frederikberg.pai.contract.SettingSchema
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** The controls a registry row is drawn with. */
enum class SettingControl {
    /** A switch, saved on change. */
    Toggle,

    /** One of the schema's choices, saved on change. */
    Choice,

    /** A number typed and saved on request. */
    Number,

    /** A number that can be off: a switch turns it on at the schema's default, or off (`null`). */
    OptionalNumber,

    /** Free text; empty is `null`. */
    Text,

    /** One entry per line or comma-separated. */
    List,

    /** A JSON object; empty is `null`. */
    Json,
}

/** Why typed text means nothing for a key. Only the shape is judged; every bound is the server's. */
enum class SettingProblem { NotANumber, NotAWholeNumber, NotJson, NotAnObject }

/** What typed text means for a key, or why it means nothing. */
sealed interface ParsedSetting {
    data class Value(
        val value: JsonElement,
    ) : ParsedSetting

    data class Invalid(
        val problem: SettingProblem,
    ) : ParsedSetting
}

/**
 * One registry key as a row: the control its kind calls for, what it holds now, and how text typed
 * into it becomes a value. The schema is the server's, so a key the server adds later is drawn by
 * this rule with no change here, and no bound or default of the app's is involved.
 */
data class SettingField(
    val key: String,
    val schema: SettingSchema,
    val value: JsonElement,
) {
    val label: String get() = schema.label.ifBlank { key }
    val help: String get() = schema.help
    val warning: String? get() = schema.warning
    val control: SettingControl get() = controlOf(schema) ?: SettingControl.Text

    /** Switches and choices save when changed; text, numbers, lists and JSON when asked. */
    val savesOnChange: Boolean get() = control == SettingControl.Toggle || control == SettingControl.Choice

    val isOn: Boolean get() = (value as? JsonPrimitive)?.booleanOrNull ?: false

    /** The chosen entry of a [SettingControl.Choice]. */
    val choice: String get() = value.text ?: schema.default.text.orEmpty()

    /** Whether an optional number is on. */
    val isNumberOn: Boolean get() = value !is JsonNull

    /** The value as it is typed into its field. */
    val storedText: String
        get() =
            when (val v = value) {
                is JsonNull -> ""
                is JsonPrimitive -> v.contentOrNull.orEmpty().let { if (v.isString) it else numberText(v) }
                is JsonArray -> v.mapNotNull { it.text }.joinToString("\n")
                is JsonObject -> PRETTY.encodeToString(JsonObject.serializer(), v)
            }

    /** The value an optional number takes when its switch is turned on. */
    val valueWhenTurnedOn: JsonElement get() = schema.default

    fun parse(text: String): ParsedSetting =
        when (control) {
            SettingControl.Toggle, SettingControl.Choice -> ParsedSetting.Value(JsonPrimitive(text))
            SettingControl.Number, SettingControl.OptionalNumber -> parseNumber(text)
            SettingControl.Text -> {
                val trimmed = text.trim()
                ParsedSetting.Value(if (trimmed.isEmpty()) JsonNull else JsonPrimitive(trimmed))
            }
            SettingControl.List -> ParsedSetting.Value(JsonArray(entriesOf(text).map { JsonPrimitive(it) }))
            SettingControl.Json -> parseObject(text)
        }

    private fun parseNumber(text: String): ParsedSetting {
        val number =
            text
                .trim()
                .replace(',', '.')
                .toDoubleOrNull()
                ?.takeIf { it.isFinite() }
                ?: return ParsedSetting.Invalid(SettingProblem.NotANumber)
        if (schema.kind == SettingKind.Int) {
            if (number != Math.rint(number) || Math.abs(number) >= WHOLE_LIMIT) {
                return ParsedSetting.Invalid(SettingProblem.NotAWholeNumber)
            }
            return ParsedSetting.Value(JsonPrimitive(number.toLong()))
        }
        return ParsedSetting.Value(JsonPrimitive(number))
    }

    private fun parseObject(text: String): ParsedSetting {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return ParsedSetting.Value(JsonNull)
        val parsed =
            try {
                Json.parseToJsonElement(trimmed)
            } catch (e: SerializationException) {
                return ParsedSetting.Invalid(SettingProblem.NotJson)
            }
        if (parsed !is JsonObject) return ParsedSetting.Invalid(SettingProblem.NotAnObject)
        return ParsedSetting.Value(if (parsed.isEmpty()) JsonNull else parsed)
    }

    companion object {
        private const val WHOLE_LIMIT = 9e15
        private val PRETTY = Json { prettyPrint = true }

        /** The row for [key], or null for a kind this build cannot draw. */
        fun of(
            key: String,
            schema: SettingSchema,
            value: JsonElement,
        ): SettingField? = if (controlOf(schema) == null) null else SettingField(key, schema, value)

        private fun controlOf(schema: SettingSchema): SettingControl? =
            when (schema.kind) {
                SettingKind.Bool -> SettingControl.Toggle
                SettingKind.Enum -> SettingControl.Choice
                SettingKind.Int, SettingKind.Float ->
                    if (schema.nullable) SettingControl.OptionalNumber else SettingControl.Number
                SettingKind.String, SettingKind.Uuid -> SettingControl.Text
                SettingKind.StringList -> SettingControl.List
                SettingKind.Json -> SettingControl.Json
                else -> null
            }

        /**
         * What a choice is called: a word in sentence case, an identifier (a model id such as
         * `eleven_flash_v2_5`) as it is, since changing its spelling would name something else.
         */
        fun choiceLabel(choice: String): String =
            if ('_' in choice) choice else choice.replaceFirstChar { it.uppercase() }

        /** A list as typed: one entry per line or comma-separated, blanks dropped. */
        fun entriesOf(text: String): List<String> =
            text.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }

        private fun numberText(primitive: JsonPrimitive): String {
            val number = primitive.doubleOrNull ?: return primitive.content
            return if (number == Math.rint(number) && Math.abs(number) < 1e15) number.toLong().toString() else primitive.content
        }
    }
}

private val JsonElement.text: String? get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
