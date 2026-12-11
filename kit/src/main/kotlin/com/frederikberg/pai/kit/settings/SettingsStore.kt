package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.SettingScope
import com.frederikberg.pai.contract.SettingSchema
import com.frederikberg.pai.contract.SettingsResponse
import com.frederikberg.pai.kit.api.getSettings
import com.frederikberg.pai.kit.api.patchPersonSettings
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** What the registry says right now: the schema, the caller's values, and the last refused write. */
data class SettingsState(
    /** Empty until the first answer, from the server or from the copy of the last one. */
    val schema: Map<String, SettingSchema> = emptyMap(),
    val person: JsonObject = JsonObject(emptyMap()),
    /** Whether the server has answered in this run: what a page waits for before it draws a row. */
    val isLoaded: Boolean = false,
    val loadError: String? = null,
    /** In words, for the screen to show once and [SettingsStore.clearRefusal] to forget. */
    val refusal: String? = null,
) {
    /** The key as a row, or null when the caller has none, the server keeps it off the screens, or this build cannot draw its kind. */
    fun field(key: String): SettingField? {
        val schema = schema[key]?.takeIf { it.ui && it.scope == SettingScope.Person } ?: return null
        val value = person[key] ?: return null
        return SettingField.of(key, schema, value)
    }

    /** The rows of [keys] in the order given, without the ones the caller does not have. */
    fun fields(keys: List<String>): List<SettingField> = keys.mapNotNull(::field)

    /** The person's order of apps ([com.frederikberg.pai.kit.nav.AppOrder]); empty until their settings have been read. */
    val appOrder: List<String>
        get() = (person[APP_ORDER] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

    /** Whether no push can reach any of the person's devices: every push switch they have is off. */
    val reachesNoDevice: Boolean
        get() {
            val switches = PUSH_SWITCHES.mapNotNull { (person[it] as? JsonPrimitive)?.booleanOrNull }
            return switches.isNotEmpty() && switches.none { it }
        }

    companion object {
        const val APP_ORDER = "app_order"
        private val PUSH_SWITCHES = listOf("push_agent_messages", "push_alerts", "push_reminders")
    }
}

/**
 * The settings the server declares once in its registry: the schema every screen draws rows from and
 * the caller's own values. A switch or a choice shows its new state at once and the server's answer
 * replaces it; a refused write puts the old values back and says why. A field saved on request
 * writes with `optimistic = false`, so a refusal leaves what was typed on screen.
 *
 * The last answer is kept in [cache], so a cold start already uses the person's order of apps while
 * the network is still being asked.
 */
class SettingsStore(
    private val api: ApiClient,
    private val cache: DiskStore,
) {
    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    private val _appOrder = MutableStateFlow<List<String>>(emptyList())

    /** The person's `app_order`, which the start screen is drawn in; empty is the default order. */
    val appOrder: StateFlow<List<String>> = _appOrder.asStateFlow()

    /** One write at a time, so a rollback restores exactly what the failed write started from. */
    private val writes = Mutex()

    /** Shows the copy of the last answer, unless the server has already answered in this run. */
    suspend fun restore() {
        val copy = withContext(Dispatchers.IO) { cache.read(CACHE_NAME, SettingsResponse.serializer()) } ?: return
        if (_state.value.schema.isEmpty()) publish(_state.value.copy(schema = copy.schema, person = copy.person))
    }

    suspend fun load() {
        try {
            val answer = api.getSettings()
            publish(_state.value.copy(schema = answer.schema, person = answer.person, isLoaded = true, loadError = null))
            keep(answer.schema, answer.person)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = _state.value.copy(loadError = e.userMessage)
        }
    }

    /** Writes any subset of the caller's keys. Returns whether the server took it. */
    suspend fun updatePerson(
        patch: Map<String, JsonElement>,
        optimistic: Boolean = true,
    ): Boolean =
        writes.withLock {
            val before = _state.value
            publish(before.copy(refusal = null))
            if (optimistic) publish(_state.value.copy(person = applied(patch, before.person, before.schema)))
            try {
                val person = api.patchPersonSettings(JsonObject(patch))
                publish(_state.value.copy(person = person))
                keep(before.schema, person)
                true
            } catch (e: CancellationException) {
                publish(_state.value.copy(person = before.person))
                throw e
            } catch (e: ApiError) {
                publish(_state.value.copy(person = before.person, refusal = refusalOf(e, before.schema)))
                false
            }
        }

    /** Writes one key. */
    suspend fun update(
        key: String,
        value: JsonElement,
        optimistic: Boolean = true,
    ): Boolean = updatePerson(mapOf(key to value), optimistic)

    /**
     * Stores the apps as the person arranged them on this phone: [sequence] is the ids on screen with
     * the line among them (from [AppOrderEdit.move]). Returns whether the server took it.
     */
    suspend fun setAppOrder(sequence: List<String>): Boolean {
        val next = AppOrderEdit.reordered(_state.value.appOrder, sequence)
        return update(SettingsState.APP_ORDER, JsonArray(next.map { JsonPrimitive(it) }))
    }

    fun clearRefusal() {
        _state.value = _state.value.copy(refusal = null)
    }

    private fun publish(next: SettingsState) {
        _state.value = next
        _appOrder.value = next.appOrder
    }

    private suspend fun keep(
        schema: Map<String, SettingSchema>,
        person: JsonObject,
    ) = withContext(Dispatchers.IO) {
        cache.write(CACHE_NAME, SettingsResponse.serializer(), SettingsResponse(schema, person))
    }

    /** The server's rule with the row it is about: "Read-aloud speed: must be at most 2". */
    private fun refusalOf(
        error: ApiError,
        schema: Map<String, SettingSchema>,
    ): String {
        val key = (error as? ApiError.Detail)?.subject ?: return error.userMessage
        val label = schema[key]?.label?.takeIf { it.isNotBlank() } ?: key
        return "$label: ${error.userMessage}"
    }

    companion object {
        private const val CACHE_NAME = "registry"

        /** The values once [patch] is applied, as the server will: a `null` on a key that is not nullable resets it to its default. */
        fun applied(
            patch: Map<String, JsonElement>,
            values: JsonObject,
            schema: Map<String, SettingSchema>,
        ): JsonObject {
            val next = values.toMutableMap()
            for ((key, value) in patch) {
                val entry = schema[key]
                next[key] = if (value is JsonNull && entry != null && !entry.nullable) entry.default else value
            }
            return JsonObject(next)
        }
    }
}
