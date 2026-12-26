package com.frederikberg.pai.kit.fixtures

import com.frederikberg.pai.contract.ContractJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Settings, devices, sign-ins, watch keys and usage; what is changed here is remembered. */
internal class SettingsWorld(
    private val world: FixtureWorld,
) {
    private val time = world.time
    private var person = parse(SettingsFixtures.PERSON) as JsonObject
    private var devices = sampleDevices()
    private var signIns = sampleSignIns()
    private var keys =
        if (world.empty) {
            emptyList()
        } else {
            listOf(
                obj(
                    "id" to SettingsFixtures.WATCH_KEY,
                    "name" to "fenix 8",
                    "hint" to "pw_a1b2",
                    "created_at" to time.at(-18, "10:00"),
                    "last_used_at" to time.at(-1, "07:15"),
                ),
            )
        }

    /** The guest's encryption key as the server keeps it; none until one is made. */
    private var encryptionKey: JsonObject? = null

    private fun parse(text: String) = ContractJson.parseToJsonElement(text)

    private fun device(
        id: String,
        kind: String,
        name: String,
        here: Boolean,
        muted: List<String>,
        pausedUntil: String? = null,
        sleep: JsonObject? = null,
    ) = obj(
        "id" to id,
        "kind" to kind,
        "name" to name,
        "this_device" to here,
        "paused_until" to pausedUntil,
        "sleep" to sleep,
        "sleep_skip_until" to null,
        "muted_channels" to muted,
        "last_success_at" to null,
    )

    private fun sampleDevices() =
        listOf(
            device(SettingsFixtures.DEVICE_THIS_PHONE, "android", "Pixel 9", true, listOf("reports")),
            device(
                SettingsFixtures.DEVICE_IPHONE,
                "iphone",
                "Waltrauds iPad",
                false,
                listOf("todos"),
                pausedUntil = "2099-01-01T07:00:00+00:00",
                sleep =
                    obj(
                        "start" to "22:00",
                        "end" to "07:00",
                        "tz" to "Europe/Berlin",
                        "active" to false,
                        "skip_until" to null,
                    ),
            ),
            device(SettingsFixtures.DEVICE_BROWSER, "browser", "Firefox on Windows", false, emptyList()),
        )

    private fun signIn(
        id: String,
        kind: String,
        name: String?,
        client: String?,
        current: Boolean,
        agent: String?,
        daysAgo: Long,
    ) = obj(
        "id" to id,
        "kind" to kind,
        "name" to name,
        "client_id" to client,
        "user_id" to uuid(0xe, 1),
        "display_name" to null,
        "user_agent" to agent,
        "first_seen_at" to time.at(-30, "09:00"),
        "last_seen_at" to time.at(-daysAgo, "12:30"),
        "revoked_at" to null,
        "active" to true,
        "current" to current,
        "agent_slug" to null,
    )

    private fun sampleSignIns() =
        listOf(
            signIn(SettingsFixtures.SIGN_IN_THIS_PHONE, "app", "Pixel 9", "pai-android", true, null, 0),
            signIn(SettingsFixtures.SIGN_IN_IPHONE, "app", "Waltrauds iPad", "pai-ios", false, null, 1),
            signIn(SettingsFixtures.SIGN_IN_BROWSER, "browser", null, null, false, "Firefox 140 on Windows", 2),
        )

    private val over get() = world.scenario == FixtureScenario.OverLimit

    private fun usage(): JsonObject {
        fun window(
            used: Double,
            resets: String,
            line: Double,
            level: String,
        ) = obj(
            "utilization" to used,
            "resets_at" to resets,
            "pace" to
                obj(
                    "line_percent" to line,
                    "delta_points" to used - line,
                    "level" to level,
                    "since" to null,
                    "since_reason" to null,
                    "forecast_percent" to used * 1.2,
                    "full_at" to null,
                ),
        )
        return obj(
            "five_hour" to window(if (over) 100.0 else 88.0, time.ahead(95), 68.0, if (over) "far_over" else "over"),
            "seven_day" to
                window(if (over) 104.0 else 93.0, time.at(2, "09:00"), 71.0, if (over) "far_over" else "over"),
            "seven_day_models" to
                listOf(
                    obj(
                        "model" to "Fable",
                        "utilization" to if (over) 100.0 else 62.0,
                        "resets_at" to time.at(2, "09:00"),
                    ),
                ),
            "reported_at" to time.ago(3),
            "guest" to
                obj(
                    "share" to
                        obj(
                            "percent" to if (over) 112.0 else 84.0,
                            "used_percent" to if (over) 56.0 else 42.0,
                            "limit_percent" to 50.0,
                            "forecast_percent" to if (over) 140.0 else 96.0,
                            "level" to if (over) "far_over" else "slightly_over",
                            "resets_at" to time.at(2, "09:00"),
                        ),
                    "plan_alert" to if (over) listOf("seven_day") else emptyList(),
                ),
            "guest_mistral" to
                obj(
                    "share" to
                        obj(
                            "percent" to if (over) 100.0 else 35.0,
                            "used_percent" to if (over) 20.0 else 7.0,
                            "limit_percent" to 20.0,
                            "level" to if (over) "far_over" else "on_pace",
                            "resets_at" to time.at(2, "09:00"),
                        ),
                    "plan_alert" to emptyList<String>(),
                    "available" to !over,
                    "until" to if (over) time.at(2, "09:00") else null,
                ),
        )
    }

    /** `GET /api/usage/credit` of a guest: what the ultra-fast sessions have left of this month. */
    private fun credit() =
        obj(
            "enabled" to true,
            "share" to
                obj(
                    "state" to if (over) "paused" else "warning",
                    "percent" to if (over) 312.0 else 84.0,
                    "level" to if (over) "far_over" else "slightly_over",
                    "resets_at" to
                        time.today
                            .plusMonths(1)
                            .withDayOfMonth(1)
                            .toString() + "T00:00:00+00:00",
                ),
        )

    private fun said(
        kind: String,
        default: Any?,
        label: String,
        help: String,
        vararg more: Pair<String, Any?>,
    ) = obj("scope" to "person", "kind" to kind, "default" to default, "label" to label, "help" to help, *more)

    private fun settings(): JsonObject {
        fun bool(
            label: String,
            default: Boolean = true,
        ) = obj(
            "scope" to "person",
            "kind" to "bool",
            "default" to default,
            "ui" to false,
            "label" to label,
            "help" to "",
        )
        return obj(
            "schema" to
                obj(
                    "notify_sessions" to bool("Sessions"),
                    "mail_sessions" to bool("Sessions by mail"),
                    "notify_todos" to bool("Todos"),
                    "notify_reports" to bool("Reports"),
                    "notify_alarm" to bool("Alarms"),
                    "recording_mode" to
                        said(
                            "enum",
                            "live",
                            "Default recording",
                            "Whether dictation transcribes while you speak (live) or after you stop (batch).",
                            "choices" to listOf("live", "batch"),
                        ),
                    "stt_language" to said("string", null, "Language", "Empty detects the language."),
                    "stt_no_verbatim" to
                        said("bool", false, "Drop filler words", "Leaves out filler words and false starts."),
                    "stt_batch_pause_s" to
                        said(
                            "int",
                            3,
                            "Pause after",
                            "What was said so far is transcribed during a pause this long.",
                            "min" to 1,
                            "max" to 30,
                        ),
                    "stt_keyterms" to
                        said("string_list", emptyList<String>(), "Words", "Words dictation listens out for."),
                    "app_order" to
                        obj(
                            "scope" to "person",
                            "kind" to "string_list",
                            "default" to listOf("sessions", "---"),
                            "ui" to false,
                            "label" to "App order",
                            "help" to "",
                        ),
                ),
            "person" to person,
            "instance" to null,
            "notification_kinds" to parse(SettingsFixtures.KINDS),
        )
    }

    fun handle(call: FixtureCall): FixtureAnswer? {
        call.match("GET", "usage")?.let { return answer(usage()) }
        call.match("GET", "usage/credit")?.let { return answer(credit()) }
        call.match("GET", "settings")?.let { return answer(settings()) }
        call.match("PATCH", "settings/person")?.let {
            person = JsonObject(person + call.body())
            return answer(obj("person" to person))
        }
        call.match("GET", "push/devices")?.let { return answer(obj("devices" to devices)) }
        call.match("PATCH", "push/devices/*")?.let { (id) ->
            devices = devices.map { if (it.str("id") == id) JsonObject(it + call.body()) else it }
            val device = devices.firstOrNull { it.str("id") == id } ?: return refusal(404, "Device not found")
            return answer(device)
        }
        call.match("GET", "sign-ins")?.let { return answer(JsonArray(signIns)) }
        call.match("POST", "sign-ins/*/revoke")?.let { (id) ->
            val found = signIns.firstOrNull { it.str("id") == id } ?: return refusal(404, "Sign-in not found")
            val revoked = found.with("revoked_at" to time.now(), "active" to false)
            signIns = signIns.map { if (it.str("id") == id) revoked else it }
            return answer(revoked)
        }
        call.match("GET", "e2e/key")?.let { return encryptionKey?.let(::answer) ?: refusal(404, "No key yet") }
        call.match("PUT", "e2e/key")?.let {
            val kept = encryptionKey
            if (kept != null && kept.str("kid") != call.body().str("kid")) return refusal(409, "You already have a key")
            return answer(kept ?: call.body().with("created_at" to time.now()).also { encryptionKey = it })
        }
        call.match("GET", "watch-keys")?.let { return answer(JsonArray(keys)) }
        call.match("POST", "watch-keys")?.let {
            val name = call.body().str("name") ?: "Watch"
            val id = uuid(0xab, keys.size + 1)
            keys =
                keys +
                obj(
                    "id" to id,
                    "name" to name,
                    "hint" to "pw_fixt",
                    "created_at" to time.now(),
                    "last_used_at" to null,
                )
            return answer(obj("id" to id, "name" to name, "key" to "pw_fixture-key-shown-once"))
        }
        call.match("DELETE", "watch-keys/*")?.let { (id) ->
            keys = keys.filterNot { it.str("id") == id }
            return answer(obj())
        }
        return null
    }
}
