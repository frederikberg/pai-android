package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** Whose a setting is: one person's, or the whole server's (owner only). */
@Serializable
@JvmInline
value class SettingScope(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Person = SettingScope("person")
        val Instance = SettingScope("instance")
        val known: Set<String> = setOf(Person, Instance).map { it.raw }.toSet()
    }
}

/** What a setting holds, which decides the control a screen draws for it. */
@Serializable
@JvmInline
value class SettingKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Bool = SettingKind("bool")
        val Int = SettingKind("int")
        val Float = SettingKind("float")
        val Enum = SettingKind("enum")
        val String = SettingKind("string")
        val StringList = SettingKind("string_list")
        val Json = SettingKind("json")
        val Uuid = SettingKind("uuid")
        val known: Set<kotlin.String> =
            setOf(Bool, Int, Float, Enum, String, StringList, Json, Uuid).map { it.raw }.toSet()
    }
}

/**
 * One setting as the server declares it: what it may hold, what it is while unset, and the words a
 * screen shows. A client draws every key from this and keeps no bounds or defaults of its own.
 */
@Serializable
data class SettingSchema(
    val scope: SettingScope,
    val kind: SettingKind,
    /** What the setting is while unset; the only default there is. */
    val default: JsonElement = JsonNull,
    val min: Double? = null,
    val max: Double? = null,
    /** A suggested step for a number control; not enforced. */
    val step: Double? = null,
    /** The accepted values of an `enum`. */
    val choices: List<String>? = null,
    @SerialName("max_len") val maxLen: Int? = null,
    @SerialName("max_items") val maxItems: Int? = null,
    @SerialName("item_max_len") val itemMaxLen: Int? = null,
    @SerialName("item_max_words") val itemMaxWords: Int? = null,
    /** True where null is a value of its own; where false, null in a write resets the key to its default. */
    val nullable: Boolean = false,
    @SerialName("owner_only") val ownerOnly: Boolean = false,
    /** False keeps it off the settings screens. */
    val ui: Boolean = true,
    @SerialName("affects_guests") val affectsGuests: Boolean = false,
    val label: String = "",
    val help: String = "",
    /** Shown beside the control when set. */
    val warning: String? = null,
)

/**
 * `GET /api/settings`. A guest's [schema] and [person] hold only the person-scoped keys that are not
 * the owner's, and [instance] is null. The values are kept as JSON because a key the server adds
 * later arrives here without this app knowing it; [PersonSettingValues] is the typed view of them.
 */
@Serializable
data class SettingsResponse(
    val schema: Map<String, SettingSchema> = emptyMap(),
    /** The caller's own values, every visible key present. */
    val person: JsonObject = JsonObject(emptyMap()),
    val instance: JsonObject? = null,
    /** The notification kinds the caller has; the keys they name are in [schema] and [person]. */
    @SerialName("notification_kinds") val notificationKinds: List<NotificationKindInfo> = emptyList(),
)

/**
 * The person-scoped keys the server declares, for typed access to [SettingsResponse.person]; the
 * schema is the authority. Every field is nullable: an owner-only key is absent for a guest, and a
 * missing value means "as the schema's default", never a default of this app's.
 */
@Serializable
data class PersonSettingValues(
    @SerialName("recording_mode") val recordingMode: VoiceSttMode? = null,
    @SerialName("stt_language") val sttLanguage: String? = null,
    @SerialName("stt_no_verbatim") val sttNoVerbatim: Boolean? = null,
    @SerialName("stt_batch_pause_s") val sttBatchPauseS: Int? = null,
    @SerialName("stt_keyterms") val sttKeyterms: List<String>? = null,
    @SerialName("call_stt_keyterms") val callSttKeyterms: List<String>? = null,
    @SerialName("playback_voice_id") val playbackVoiceId: String? = null,
    @SerialName("playback_speed") val playbackSpeed: Double? = null,
    @SerialName("call_voice_id") val callVoiceId: String? = null,
    @SerialName("call_speed") val callSpeed: Double? = null,
    @SerialName("computer_voice_id") val computerVoiceId: String? = null,
    @SerialName("computer_speed") val computerSpeed: Double? = null,
    @SerialName("computer_turn_mode") val computerTurnMode: String? = null,
    @SerialName("computer_turn_preset") val computerTurnPreset: String? = null,
    @SerialName("computer_turn_tunables") val computerTurnTunables: JsonObject? = null,
    @SerialName("notify_sessions") val notifySessions: Boolean? = null,
    @SerialName("notify_alerts") val notifyAlerts: Boolean? = null,
    @SerialName("notify_todos") val notifyTodos: Boolean? = null,
    @SerialName("notify_reports") val notifyReports: Boolean? = null,
    @SerialName("notify_reminders") val notifyReminders: Boolean? = null,
    @SerialName("notify_alarm") val notifyAlarm: Boolean? = null,
    @SerialName("mail_sessions") val mailSessions: Boolean? = null,
    @SerialName("mail_alerts") val mailAlerts: Boolean? = null,
    @SerialName("mail_address") val mailAddress: String? = null,
    @SerialName("alarm_ring_interval_s") val alarmRingIntervalS: Int? = null,
    @SerialName("alarm_ring_duration_s") val alarmRingDurationS: Int? = null,
    @SerialName("location_sign_in_id") val locationSignInId: String? = null,
    /** App ids in the person's order; the ids before the entry `---` are shown directly. */
    @SerialName("app_order") val appOrder: List<String>? = null,
    /** The model id new sessions start on; null starts on the server's default. */
    @SerialName("start_model") val startModel: String? = null,
    /** The thinking level those sessions start with; null is the model's own. */
    @SerialName("start_thinking") val startThinking: String? = null,
)

/** The `detail` of a 422 from a settings write: the setting and the rule it broke, never the value. */
@Serializable
data class SettingRefusal(
    val key: String? = null,
    val message: String = "",
)
