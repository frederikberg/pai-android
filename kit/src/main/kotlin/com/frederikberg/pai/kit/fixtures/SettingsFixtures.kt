package com.frederikberg.pai.kit.fixtures

/** A person's settings, sign-ins, push devices and usage, as a guest of the server sees them. */
object SettingsFixtures {
    const val SIGN_IN_THIS_PHONE = "00000000-0000-4000-8000-0000000000f1"
    const val SIGN_IN_BROWSER = "00000000-0000-4000-8000-0000000000f2"
    const val SIGN_IN_SIGNED_OUT = "00000000-0000-4000-8000-0000000000f3"
    const val DEVICE_THIS_PHONE = "00000000-0000-4000-8000-000000000f11"
    const val DEVICE_IPHONE = "00000000-0000-4000-8000-000000000f12"
    const val DEVICE_BROWSER = "00000000-0000-4000-8000-000000000f13"

    private const val PERSON =
        """{"push_agent_messages":true,"mail_from_agents":true,"playback_speed":1.0,"playback_voice_id":null,
            "alarm_ring_interval_s":30,"alarm_ring_duration_s":300,
            "app_order":["sessions","todos","---","usage","alarm","weather"]}"""

    val routes: Map<String, String> =
        mapOf(
            "GET /api/usage" to
                """{"five_hour":{"utilization":23.0,"resets_at":"2026-11-20T14:00:00+00:00",
                     "pace":{"line_percent":30.0,"delta_points":-7.0,"level":"on_pace"}},
                   "seven_day":{"utilization":41.0,"resets_at":"2026-11-25T09:00:00+00:00",
                     "pace":{"line_percent":25.0,"delta_points":16.0,"level":"over"}},
                   "seven_day_models":[{"model":"Fable","utilization":12.0,"resets_at":"2026-11-25T09:00:00+00:00"}],
                   "reported_at":"2026-11-20T12:30:00+00:00",
                   "guest":{"share":{"percent":38.0,"used_percent":19.0,"limit_percent":50.0,"forecast_percent":62.0,
                     "level":"slightly_over","resets_at":"2026-11-25T09:00:00+00:00"},"plan_alert":[]}}""",
            "GET /api/settings" to
                """{"schema":{
                     "push_agent_messages":{"scope":"person","kind":"bool","default":true,
                       "label":"Agent messages: push","help":"Whether an agent's message to you is pushed to your devices."},
                     "mail_from_agents":{"scope":"person","kind":"bool","default":true,
                       "label":"Mail from agents","help":"Whether mail an agent sends you is delivered."},
                     "playback_speed":{"scope":"person","kind":"float","default":1.0,"min":0.5,"max":2.0,"step":0.25,
                       "label":"Read-aloud speed","help":""},
                     "alarm_ring_interval_s":{"scope":"person","kind":"int","default":30,"min":10,"max":120,"step":1,
                       "label":"Alarm ring interval","help":"Seconds between two pushes of a ringing alarm."},
                     "app_order":{"scope":"person","kind":"string_list","default":["sessions","---"],"ui":false,
                       "label":"App order","help":""}},
                   "person":$PERSON,"instance":null}""",
            "PATCH /api/settings/person" to """{"person":$PERSON}""",
            "GET /api/sign-ins" to
                """[{"id":"$SIGN_IN_THIS_PHONE","kind":"app","name":"Pixel 9","client_id":"pai-app","user_id":null,
                     "display_name":"Alex Example","user_agent":null,"first_seen_at":"2026-11-01T08:00:00+00:00",
                     "last_seen_at":"2026-11-20T12:30:00+00:00","revoked_at":null,"active":true,"current":true,
                     "agent_slug":null},
                    {"id":"$SIGN_IN_BROWSER","kind":"browser","name":null,"client_id":null,"user_id":null,
                     "display_name":"Alex Example","user_agent":"Firefox on Linux","first_seen_at":"2026-10-12T09:00:00+00:00",
                     "last_seen_at":"2026-11-19T18:10:00+00:00","revoked_at":null,"active":true,"current":false,
                     "agent_slug":null},
                    {"id":"$SIGN_IN_SIGNED_OUT","kind":"app","name":"iPhone 17 Pro","client_id":"pai-app","user_id":null,
                     "display_name":"Alex Example","user_agent":null,"first_seen_at":"2026-09-02T08:00:00+00:00",
                     "last_seen_at":"2026-10-30T20:00:00+00:00","revoked_at":"2026-11-02T10:00:00+00:00",
                     "active":false,"current":false,"agent_slug":null}]""",
            "POST /api/sign-ins/sign-out-everywhere" to """{"revoked":2}""",
            "GET /api/push/devices" to
                """{"devices":[
                    {"id":"$DEVICE_THIS_PHONE","kind":"android","name":"Pixel 9","this_device":true,"push_enabled":true,
                     "paused_until":null,"sleep":null,"sleep_skip_until":null,"muted_channels":[],"last_success_at":null},
                    {"id":"$DEVICE_IPHONE","kind":"iphone","name":"iPhone 17 Pro","this_device":false,"push_enabled":true,
                     "paused_until":null,"sleep":{"start":"22:00","end":"07:00","tz":"Europe/Berlin","active":false,
                       "skip_until":null},"sleep_skip_until":null,"muted_channels":[],"last_success_at":null},
                    {"id":"$DEVICE_BROWSER","kind":"browser","name":"Firefox","this_device":false,"push_enabled":true,
                     "paused_until":"2099-01-01T07:00:00+00:00","sleep":null,"sleep_skip_until":null,
                     "muted_channels":[],"last_success_at":"2026-11-19T18:10:00+00:00"}]}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "POST /api/sign-ins/{id}/revoke" to
                """{"id":"$SIGN_IN_BROWSER","kind":"browser","name":null,"client_id":null,"user_id":null,
                   "display_name":null,"user_agent":null,"first_seen_at":"2026-10-12T09:00:00+00:00",
                   "last_seen_at":"2026-11-19T18:10:00+00:00","revoked_at":"2026-11-20T12:30:00+00:00","active":false,
                   "current":false,"agent_slug":null}""",
            "PATCH /api/push/devices/{id}" to
                """{"id":"$DEVICE_BROWSER","push_enabled":true,"paused_until":null,"sleep":null,"sleep_skip_until":null,
                   "muted_channels":[]}""",
        )
}
