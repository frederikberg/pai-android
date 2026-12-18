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

    /**
     * `GET /api/help?client=android` as the server answered a guest; the owner's name in its words is
     * replaced by "the owner".
     */
    const val HELP =
        """
            {"guide":[
              {"id":"welcome","title":"Hi, this is PAI","text":"An AI assistant you can talk to. It runs on the owner's computer, in a space of its own just for you.","symbol":"welcome","entries":[
              ]},
              {"id":"talk","title":"Start a session and talk","text":"Every conversation is a session. Start one with New session, then type, or press the microphone and speak.","symbol":"new-session","entries":[
              ]},
              {"id":"states","title":"The dot says what it is doing","text":"Each session in the list has a coloured dot.","symbol":null,"entries":[
                {"id":"state-working","name":"Working","text":"PAI is busy with your message. You can close the app meanwhile; it carries on.","symbol":"state:working","app":null},
                {"id":"state-done","name":"Done","text":"PAI has answered and waits for your next message.","symbol":"state:done","app":null},
                {"id":"state-blocked","name":"Waiting on you","text":"PAI asked you something and cannot go on until you answer.","symbol":"state:blocked","app":null},
                {"id":"state-closed","name":"Closed","text":"Nothing is running. Write to it and it picks up where it left off. Sessions close by themselves after a quiet while.","symbol":"state:closed","app":null}
              ]},
              {"id":"apps","title":"Your apps","text":"Todos, Alarm, Weather and more are one tap away under Apps.","symbol":"apps","entries":[
              ]},
              {"id":"help","title":"Help is always there","text":"Settings › Help explains every sign and word in PAI. The heart in a session sends the owner feedback.","symbol":"settings","entries":[
              ]}
            ],"sections":[
              {"id":"about","title":"What PAI is","lead":"PAI is an AI assistant you talk to in writing or by voice: Claude, made by Anthropic, running on the owner's computer.","entries":[
                {"id":"session","name":"Session","text":"One conversation with PAI. Start as many as you like; each keeps its own thread.","symbol":"new-session","app":null},
                {"id":"own-space","name":"Your own space","text":"Your sessions, your files and what PAI remembers from them stay in a space of your own, apart from other people's.","symbol":null,"app":null},
                {"id":"memory","name":"Memory","text":"PAI remembers what you talked about in earlier sessions and looks it up when it helps.","symbol":null,"app":null}
              ]},
              {"id":"sessions","title":"Sessions","lead":"Every conversation is a session. The dot beside each one says what it is doing.","entries":[
                {"id":"new-session","name":"New session","text":"Starts a fresh conversation. Write your first message and send it; PAI names the session by itself.","symbol":"new-session","app":null},
                {"id":"state-working","name":"Working","text":"PAI is busy with your message. You can close the app meanwhile; it carries on.","symbol":"state:working","app":null},
                {"id":"state-done","name":"Done","text":"PAI has answered and waits for your next message.","symbol":"state:done","app":null},
                {"id":"state-blocked","name":"Waiting on you","text":"PAI asked you something and cannot go on until you answer.","symbol":"state:blocked","app":null},
                {"id":"state-error","name":"Needs attention","text":"Something went wrong in this session. Open it to see what happened.","symbol":"state:error","app":null},
                {"id":"state-starting","name":"Starting","text":"The session is being set up. This takes a few seconds.","symbol":"state:starting","app":null},
                {"id":"state-closed","name":"Closed","text":"Nothing is running. Write to it and it picks up where it left off. Sessions close by themselves after a quiet while.","symbol":"state:closed","app":null},
                {"id":"pin","name":"Pin","text":"Keeps a session at the top of the list.","symbol":"pin","app":null},
                {"id":"folder","name":"Folder","text":"Starts a session in one folder of your space, so PAI works with the files in it. A star marks a favourite folder.","symbol":"folder","app":null},
                {"id":"no-memory","name":"No memory","text":"A session that reads nothing PAI remembers and leaves nothing behind: once it is closed, it is deleted for good.","symbol":null,"app":null},
                {"id":"model","name":"Model and thinking","text":"Which Claude model answers, and how long it thinks first. The default fits almost always.","symbol":null,"app":null}
              ]},
              {"id":"talking","title":"Writing and talking","lead":"Write in the box at the bottom of a session, or speak.","entries":[
                {"id":"send","name":"Send","text":"Sends your message. While PAI is still busy, it waits and is handed over as soon as PAI is free.","symbol":"send","app":null},
                {"id":"dictate","name":"Microphone","text":"Speak instead of typing: your words appear in the box as text. Stop, read it over, then send.","symbol":"microphone","app":null},
                {"id":"holding-silence","name":"Rec · holding silence","text":"You are quiet, so nothing is being sent. It still listens and goes on the moment you speak.","symbol":null,"app":null},
                {"id":"muted","name":"Muted","text":"The recording is paused and hears nothing until you unmute it.","symbol":null,"app":null},
                {"id":"listen","name":"Listen","text":"Reads a reply aloud. Pick the voice and speed in Settings › Voices.","symbol":"listen","app":null},
                {"id":"plus-menu","name":"The + menu","text":"Adds photos and files to your message. Below them are actions for a session that is running.","symbol":"attach","app":null},
                {"id":"interrupt","name":"Interrupt","text":"Stops what PAI is doing right now.","symbol":null,"app":null},
                {"id":"undo-send","name":"Undo send","text":"Takes back messages PAI has not picked up yet. They go back into the box.","symbol":null,"app":null},
                {"id":"send-now","name":"Send now","text":"Hands your waiting message to PAI at once, instead of after its current step.","symbol":null,"app":null},
                {"id":"background","name":"Move to background","text":"Lets a long task keep running in the background, so PAI can read your message meanwhile.","symbol":null,"app":null}
              ]},
              {"id":"questions","title":"Questions from PAI","lead":"When PAI needs a choice from you, it asks with a card of answers instead of plain text.","entries":[
                {"id":"decision","name":"Question card","text":"Tap an answer to put it into your message; it reaches PAI when you send. \"In your message\" marks an answer that is waiting to go.","symbol":"decision","app":null},
                {"id":"blocks","name":"blocks","text":"PAI waits for this answer before it goes on.","symbol":null,"app":null},
                {"id":"todo","name":"Todo","text":"Turns the question into a todo in your list, for later.","symbol":null,"app":null},
                {"id":"dismiss","name":"Dismiss","text":"Puts the question away without answering it.","symbol":null,"app":null},
                {"id":"transfer","name":"Transfer","text":"Hands the question over to another session.","symbol":null,"app":null},
                {"id":"open-items","name":"Open items","text":"Every question still waiting for you, from all sessions, in one list.","symbol":null,"app":null}
              ]},
              {"id":"apps","title":"Apps","lead":"Small apps beside your sessions.","entries":[
                {"id":"apps","name":"Apps","text":"Opens your apps from anywhere in PAI.","symbol":"apps","app":null},
                {"id":"todos","name":"Todos","text":"Lists of things to do, your own or shared with others.","symbol":"app:todos","app":"todos"},
                {"id":"alarm","name":"Alarm","text":"One-off alarms that ring on your phone until you stop them.","symbol":"app:alarm","app":"alarm"},
                {"id":"weather","name":"Weather","text":"Rain in the next hour and the next twelve where you are, and the forecast. A percentage is the chance of rain.","symbol":"app:weather","app":"weather"},
                {"id":"usage","name":"Usage","text":"How much of the Claude plan behind PAI is used. Everyone shares it.","symbol":"app:usage","app":"usage"},
                {"id":"reports","name":"Reports","text":"Longer pages PAI wrote for you to read in your own time, like a plan or a summary.","symbol":"app:reports","app":"reports"},
                {"id":"notifications","name":"Notifications","text":"Everything PAI told you, kept in one list. The bell opens it; its number counts what you have not read.","symbol":"app:notifications","app":"notifications"},
                {"id":"magic","name":"Magic","text":"Your Magic decks, an online table to play on, and a referee to ask.","symbol":"app:magic","app":"magic"}
              ]},
              {"id":"signs","title":"Signs and numbers","lead":"The small marks at the top of a screen and in the Usage app.","entries":[
                {"id":"bell","name":"Bell","text":"Notifications. The number counts what you have not read yet.","symbol":"bell","app":null},
                {"id":"settings","name":"Settings","text":"Notifications, looks, voices, your devices, and this Help.","symbol":"settings","app":null},
                {"id":"feedback","name":"Heart","text":"Feedback: tell the owner what works, what does not, or what you wish for. He reads it, and PAI may keep it in mind as how you like things.","symbol":"feedback","app":null},
                {"id":"guest-usage","name":"Hourglass with a percent","text":"How much of the guests' share of the week is used, by all guests together. The colour is where it is heading: green on track, yellow or orange close to the limit, red over it. Nothing stops when it is full.","symbol":"guest-usage","app":null},
                {"id":"plan-alert","name":"Warning sign","text":"The plan itself is nearly full. Work may slow down or stop for everyone until it resets.","symbol":"plan-alert","app":null},
                {"id":"windows","name":"5-hour and 7-day","text":"The plan's two limits: how much can be used within five hours and within a week.","symbol":null,"app":null},
                {"id":"model-window","name":"7-day Fable","text":"A weekly limit for one Claude model, Fable, which counts on its own besides the plan's week.","symbol":null,"app":null}
              ]}
            ]}
        """

    val routes: Map<String, String> =
        mapOf(
            "GET /api/help" to HELP,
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
