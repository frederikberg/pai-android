package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.NotificationKindInfo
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** What the registry says right now: the schema, the caller's values, the notification kinds, and the last refused write. */
data class SettingsState(
    val schema: Map<String, SettingSchema> = emptyMap(),
    val person: JsonObject = JsonObject(emptyMap()),
    /** The kinds the caller has, in the order they are drawn. */
    val kinds: List<NotificationKindInfo> = emptyList(),
    /** Whether the server has answered in this run: what a page waits for before it draws a row. */
    val isLoaded: Boolean = false,
    val loadError: String? = null,
    /** In words, for the screen to show and [SettingsStore.clearRefusal] to forget. */
    val refusal: String? = null,
) {
    /** Whether the switch [key] is on: its value, else the schema's default, else on. */
    fun isOn(key: String): Boolean =
        (person[key] as? JsonPrimitive)?.booleanOrNull
            ?: (schema[key]?.default as? JsonPrimitive)?.booleanOrNull
            ?: true

    /** The model new sessions start on, and its thinking level; null is the server's default. */
    val startModel: String? get() = (person[START_MODEL] as? JsonPrimitive)?.contentOrNull
    val startThinking: String? get() = (person[START_THINKING] as? JsonPrimitive)?.contentOrNull

    /** The person's order of apps ([com.frederikberg.pai.kit.nav.AppOrder]); empty until their settings have been read. */
    val appOrder: List<String>
        get() = (person[APP_ORDER] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

    companion object {
        const val APP_ORDER = "app_order"
        const val START_MODEL = "start_model"
        const val START_THINKING = "start_thinking"
    }
}

/**
 * The settings the server declares once in its registry: the person's own values and the list of
 * notification kinds whose switches live among them. A switch shows its new state at once and the
 * server's answer replaces it; a refused write puts the old values back and says why.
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
        if (!_state.value.isLoaded) {
            publish(_state.value.copy(schema = copy.schema, person = copy.person, kinds = copy.notificationKinds))
        }
    }

    suspend fun load() {
        try {
            val answer = api.getSettings()
            publish(
                _state.value.copy(
                    schema = answer.schema,
                    person = answer.person,
                    kinds = answer.notificationKinds,
                    isLoaded = true,
                    loadError = null,
                ),
            )
            keep()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.value = _state.value.copy(loadError = e.userMessage)
        }
    }

    /** Writes one of the caller's keys. Returns whether the server took it. */
    suspend fun update(
        key: String,
        value: JsonElement,
    ): Boolean = update(mapOf(key to value))

    /** Writes several of the caller's keys in one request, which takes all of them or none. */
    suspend fun update(values: Map<String, JsonElement>): Boolean =
        writes.withLock {
            val before = _state.value
            publish(before.copy(refusal = null, person = JsonObject(before.person + values)))
            try {
                val person = api.patchPersonSettings(JsonObject(values))
                publish(_state.value.copy(person = person))
                keep()
                true
            } catch (e: CancellationException) {
                publish(_state.value.copy(person = before.person))
                throw e
            } catch (e: ApiError) {
                publish(_state.value.copy(person = before.person, refusal = e.userMessage))
                false
            }
        }

    /** Writes a notification switch of a kind: its everywhere switch or its mail switch. */
    suspend fun setSwitch(
        key: String,
        on: Boolean,
    ): Boolean = update(key, JsonPrimitive(on))

    /**
     * Stores the apps as the person arranged them on this phone: [sequence] is the ids on screen with
     * the line among them (from [AppOrderEdit.dragged]). Returns whether the server took it.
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

    private suspend fun keep() {
        val now = _state.value
        withContext(Dispatchers.IO) {
            cache.write(
                CACHE_NAME,
                SettingsResponse.serializer(),
                SettingsResponse(now.schema, now.person, null, now.kinds),
            )
        }
    }

    private companion object {
        const val CACHE_NAME = "registry"
    }
}
