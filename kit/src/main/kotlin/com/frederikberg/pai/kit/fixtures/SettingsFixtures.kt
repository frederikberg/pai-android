package com.frederikberg.pai.kit.fixtures

/** A person's settings, push devices and usage, as a guest of the server sees them. */
object SettingsFixtures {
    const val DEVICE_THIS_PHONE = "00000000-0000-4000-8000-000000000f11"
    const val DEVICE_IPHONE = "00000000-0000-4000-8000-000000000f12"
    const val DEVICE_BROWSER = "00000000-0000-4000-8000-000000000f13"
    const val SIGN_IN_THIS_PHONE = "00000000-0000-4000-8000-000000000f21"
    const val SIGN_IN_IPHONE = "00000000-0000-4000-8000-000000000f22"
    const val SIGN_IN_BROWSER = "00000000-0000-4000-8000-000000000f23"
    const val WATCH_KEY = "00000000-0000-4000-8000-000000000f31"

    private const val PERSON =
        """{"notify_sessions":true,"mail_sessions":true,"notify_todos":true,"notify_reports":false,
            "notify_alarm":true,"playback_speed":1.0,"alarm_ring_interval_s":30,"alarm_ring_duration_s":300,
            "app_order":["sessions","todos","---","usage","alarm","weather"]}"""

    private const val KINDS =
        """[{"id":"sessions","label":"Sessions","help":"What your agents write to you.",
              "everywhere_key":"notify_sessions","mail_key":"mail_sessions","pushed_in_use":false,"in_feed":true,
              "kinds":["agent"],"reaches":["iphone","browser","android"]},
            {"id":"todos","label":"Todos","help":"Nudges you set on a todo.",
              "everywhere_key":"notify_todos","mail_key":null,"pushed_in_use":true,"in_feed":true,
              "kinds":["todo"],"reaches":["iphone","browser","android"]},
            {"id":"reports","label":"Reports","help":"A new report in your Reports app.",
              "everywhere_key":"notify_reports","mail_key":null,"pushed_in_use":false,"in_feed":true,
              "kinds":["report"],"reaches":["iphone","browser","android"]},
            {"id":"alarm","label":"Alarms","help":"An alarm ringing.",
              "everywhere_key":"notify_alarm","mail_key":null,"pushed_in_use":true,"in_feed":false,
              "kinds":[],"reaches":["iphone","android"]}]"""

    private val usageGuest =
        """{"five_hour":{"utilization":23.0,"resets_at":"2026-11-20T14:00:00+00:00",
             "pace":{"line_percent":30.0,"delta_points":-7.0,"level":"on_pace"}},
           "seven_day":{"utilization":41.0,"resets_at":"2026-11-25T09:00:00+00:00",
             "pace":{"line_percent":25.0,"delta_points":16.0,"level":"over"}},
           "seven_day_models":[{"model":"Fable","utilization":12.0,"resets_at":"2026-11-25T09:00:00+00:00"}],
           "reported_at":"2026-11-20T12:30:00+00:00",
           "guest":{"share":{"percent":38.0,"used_percent":19.0,"limit_percent":50.0,"forecast_percent":62.0,
             "level":"slightly_over","resets_at":"2026-11-25T09:00:00+00:00"},"plan_alert":[]}}"""

    val routes: Map<String, String> =
        mapOf(
            "GET /api/usage" to usageGuest,
            "GET /api/settings" to
                """{"schema":{
                     "notify_sessions":{"scope":"person","kind":"bool","default":true,"ui":false,"label":"Sessions","help":""},
                     "mail_sessions":{"scope":"person","kind":"bool","default":true,"ui":false,"label":"Sessions by mail","help":""},
                     "notify_todos":{"scope":"person","kind":"bool","default":true,"ui":false,"label":"Todos","help":""},
                     "notify_reports":{"scope":"person","kind":"bool","default":true,"ui":false,"label":"Reports","help":""},
                     "notify_alarm":{"scope":"person","kind":"bool","default":true,"ui":false,"label":"Alarms","help":""},
                     "app_order":{"scope":"person","kind":"string_list","default":["sessions","---"],"ui":false,
                       "label":"App order","help":""}},
                   "person":$PERSON,"instance":null,"notification_kinds":$KINDS}""",
            "PATCH /api/settings/person" to """{"person":$PERSON}""",
            "GET /api/push/devices" to
                """{"devices":[
                    {"id":"$DEVICE_THIS_PHONE","kind":"android","name":"Pixel 9","this_device":true,
                     "paused_until":null,"sleep":null,"sleep_skip_until":null,"muted_channels":["reports"],
                     "last_success_at":null},
                    {"id":"$DEVICE_IPHONE","kind":"iphone","name":"Alex's iPhone","this_device":false,
                     "paused_until":"2099-01-01T07:00:00+00:00","sleep":{"start":"22:00","end":"07:00",
                       "tz":"Europe/Berlin","active":false,"skip_until":null},
                     "sleep_skip_until":null,"muted_channels":["todos"],"last_success_at":null},
                    {"id":"$DEVICE_BROWSER","kind":"browser","name":"Firefox on Linux","this_device":false,
                     "paused_until":null,"sleep":null,"sleep_skip_until":null,"muted_channels":[],
                     "last_success_at":null}]}""",
            "GET /api/sign-ins" to
                """[{"id":"$SIGN_IN_THIS_PHONE","kind":"app","name":"Pixel 9","client_id":"pai-android",
                     "user_id":null,"display_name":null,"user_agent":null,
                     "first_seen_at":"2026-11-10T09:00:00+00:00","last_seen_at":"2026-11-20T12:30:00+00:00",
                     "revoked_at":null,"active":true,"current":true,"agent_slug":null},
                    {"id":"$SIGN_IN_IPHONE","kind":"app","name":"Alex's iPhone","client_id":"pai-ios",
                     "user_id":null,"display_name":null,"user_agent":null,
                     "first_seen_at":"2026-11-01T09:00:00+00:00","last_seen_at":"2026-11-19T18:00:00+00:00",
                     "revoked_at":null,"active":true,"current":false,"agent_slug":null},
                    {"id":"$SIGN_IN_BROWSER","kind":"browser","name":null,"client_id":null,
                     "user_id":null,"display_name":null,"user_agent":"Firefox 140 on Linux",
                     "first_seen_at":"2026-10-01T09:00:00+00:00","last_seen_at":"2026-11-18T08:00:00+00:00",
                     "revoked_at":null,"active":true,"current":false,"agent_slug":null}]""",
            "POST /api/sign-ins/sign-out-everywhere" to """{"revoked":3}""",
            "GET /api/watch-keys" to
                """[{"id":"$WATCH_KEY","name":"fenix 8","hint":"pw_a1b2","created_at":"2026-11-02T10:00:00+00:00",
                     "last_used_at":"2026-11-19T07:15:00+00:00"}]""",
            "POST /api/watch-keys" to """{"id":"$WATCH_KEY","name":"fenix 8","key":"pw_fixture-key-shown-once"}""",
        )

    val patterns: Map<String, String> =
        mapOf(
            "POST /api/sign-ins/{id}/revoke" to
                """{"id":"$SIGN_IN_IPHONE","kind":"app","name":"Alex's iPhone","client_id":"pai-ios",
                   "first_seen_at":"2026-11-01T09:00:00+00:00","last_seen_at":"2026-11-19T18:00:00+00:00",
                   "revoked_at":"2026-11-20T12:31:00+00:00","active":false,"current":false}""",
            "DELETE /api/watch-keys/{id}" to "{}",
            "PATCH /api/push/devices/{id}" to
                """{"id":"$DEVICE_THIS_PHONE","paused_until":null,"sleep":null,"sleep_skip_until":null,
                   "muted_channels":["reports"]}""",
        )
}
