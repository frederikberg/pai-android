package com.frederikberg.pai.ui.kit

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiHueColors
import com.frederikberg.pai.ui.theme.PaiTokens

/**
 * The hues of the shared vocabulary of signs. [paiHue] is the hue of this app's own colours that draws it; a neutral
 * sign takes the colour of the text around it.
 */
enum class SignHue(
    val id: String,
    val paiHue: PaiHue?,
) {
    Blue("blue", PaiHue.Blue),
    Blue400("blue-400", PaiHue.Blue),
    Green("green", PaiHue.Green),
    Amber("amber", PaiHue.Amber),
    Red("red", PaiHue.Red),
    Sky("sky", PaiHue.Sky),
    Rose("rose", PaiHue.Rose),
    Violet("violet", PaiHue.Violet),
    Teal("teal", PaiHue.Teal),
    Indigo("indigo", PaiHue.Indigo),
    Fuchsia("fuchsia", PaiHue.Fuchsia),
    Grey("grey", PaiHue.Grey),
    Neutral("neutral", null),
}

/** The colours a sign draws with on a quiet surface: its hue's own, or the grey of the words around it when neutral. */
fun SignHue.drawn(tokens: PaiTokens): PaiHueColors = paiHue?.let { tokens.hue(it) } ?: tokens.grey

/**
 * The one table of what each thing is called, which icon draws it and which hue it has, on every screen, tile and
 * shortcut. [id] is the id of the same thing in the vocabulary all clients of PAI share
 * (`contract/src/test/resources/api-contract/signs.json`, a copy of the server's `shared/signs.json`), and
 * `SignsTest` holds this table to it. A new sign is a line in the shared file first.
 *
 * A state is a dot or a ring in its hue; [icon] of one that carries a mark beside the dot is that mark, and 0 for
 * the others.
 */
enum class Sign(
    val id: String,
    val title: String,
    val short: String?,
    val hue: SignHue,
    @get:DrawableRes val icon: Int,
    /** For a tinted square and a selected navigation item; a filled and an outlined drawing are one sign. */
    @get:DrawableRes val filled: Int = icon,
) {
    Session("app:sessions", "Session", null, SignHue.Blue, R.drawable.ic_forum, R.drawable.ic_forum_fill),
    Ultrafast("kind:ultrafast", "Ultra-fast", null, SignHue.Green, R.drawable.ic_hare, R.drawable.ic_hare_fill),
    Folder("folder", "Folder", null, SignHue.Neutral, R.drawable.ic_folder),
    NoMemory("no-memory", "No memory", null, SignHue.Neutral, R.drawable.ic_visibility_off),
    HideSession("hide-session", "Hide", null, SignHue.Neutral, R.drawable.ic_playlist_remove),
    Subagents("subagents", "Subagents", null, SignHue.Neutral, R.drawable.ic_group),
    Terminal("terminal", "Terminal", null, SignHue.Neutral, R.drawable.ic_terminal),
    Scheduled("app:scheduler", "Scheduled", null, SignHue.Sky, R.drawable.ic_calendar_clock),
    Apps("apps", "Apps", null, SignHue.Neutral, R.drawable.ic_grid_view),
    QuickActions(
        "app:quick-actions",
        "Quick Actions",
        null,
        SignHue.Violet,
        R.drawable.ic_touch_app,
        R.drawable.ic_touch_app_fill,
    ),
    Todos("app:todos", "Todos", null, SignHue.Green, R.drawable.ic_checklist),
    NewTodo("new-todo", "New todo", null, SignHue.Green, R.drawable.ic_playlist_add),
    Bell("bell", "Notifications", null, SignHue.Rose, R.drawable.ic_notifications, R.drawable.ic_notifications_fill),
    Reports(
        "app:reports",
        "Reports",
        null,
        SignHue.Indigo,
        R.drawable.ic_description,
        R.drawable.ic_description_fill,
    ),
    OpenItems("open-items", "Open items", null, SignHue.Indigo, R.drawable.ic_inbox),
    Alarm("app:alarm", "Alarm", null, SignHue.Amber, R.drawable.ic_alarm, R.drawable.ic_alarm_fill),
    Weather("app:weather", "Weather", null, SignHue.Sky, R.drawable.ic_rainy, R.drawable.ic_rainy_fill),
    Usage("app:usage", "Usage", null, SignHue.Teal, R.drawable.ic_speed),
    Settings("settings", "Settings", null, SignHue.Neutral, R.drawable.ic_settings),
    Help("help", "Help", null, SignHue.Neutral, R.drawable.ic_support, R.drawable.ic_support_fill),
    Starting("state:starting", "Starting…", "Starting", SignHue.Blue400, 0),
    Working("state:working", "Working", null, SignHue.Green, 0),
    Done("state:done", "Done", null, SignHue.Green, 0),
    Waiting("state:blocked", "Waiting on you", "Waiting", SignHue.Amber, R.drawable.ic_help, R.drawable.ic_help_fill),
    Attention(
        "state:error",
        "Needs attention",
        "Attention",
        SignHue.Red,
        R.drawable.ic_error,
        R.drawable.ic_error_fill,
    ),
    Closed("state:closed", "Closed", null, SignHue.Grey, 0),
    Pin("pin", "Pinned", "Pin", SignHue.Neutral, R.drawable.ic_keep, R.drawable.ic_keep_fill),
    Add("new-session", "Add", "+", SignHue.Neutral, R.drawable.ic_add),
    Send("send", "Send", null, SignHue.Blue, R.drawable.ic_arrow_upward),
    SendNow("send-now", "Send now", null, SignHue.Neutral, R.drawable.ic_vertical_align_top),
    MoveToBackground(
        "move-to-background",
        "Move to background",
        "Background",
        SignHue.Neutral,
        R.drawable.ic_vertical_align_bottom,
    ),
    Stop("stop", "Stop", null, SignHue.Neutral, R.drawable.ic_stop, R.drawable.ic_stop_fill),
    UndoSend("undo-send", "Undo send", null, SignHue.Neutral, R.drawable.ic_undo),
    Dictate("microphone", "Dictate", null, SignHue.Neutral, R.drawable.ic_mic, R.drawable.ic_mic_fill),
    Mute("mute", "Mute", null, SignHue.Neutral, R.drawable.ic_mic_off),
    Call("call", "Call", null, SignHue.Neutral, R.drawable.ic_call, R.drawable.ic_call_fill),
    Listen("listen", "Listen", null, SignHue.Neutral, R.drawable.ic_play_arrow, R.drawable.ic_play_arrow_fill),
    ReadRepliesAloud(
        "read-replies-aloud",
        "Read replies aloud",
        "Read aloud",
        SignHue.Neutral,
        R.drawable.ic_headphones,
    ),
    TakePhoto(
        "take-photo",
        "Take photo",
        "Camera",
        SignHue.Neutral,
        R.drawable.ic_photo_camera,
        R.drawable.ic_photo_camera_fill,
    ),
    AddPhoto("add-photo", "Add photo", "Photo", SignHue.Neutral, R.drawable.ic_photo_library),
    AddFile("add-file", "Add file", "File", SignHue.Neutral, R.drawable.ic_attach_file),
    Question("decision", "Question", null, SignHue.Amber, R.drawable.ic_help, R.drawable.ic_help_fill),
    ReportProblem(
        "feedback",
        "Report a problem",
        null,
        SignHue.Neutral,
        R.drawable.ic_feedback,
        R.drawable.ic_feedback_fill,
    ),
    Warning("plan-alert", "Warning", null, SignHue.Red, R.drawable.ic_warning, R.drawable.ic_warning_fill),
    Lock("lock", "Lock", null, SignHue.Neutral, R.drawable.ic_lock, R.drawable.ic_lock_fill),
    GuestShare("guest-usage", "Guests' share", "Share", SignHue.Neutral, R.drawable.ic_hourglass_top),
    Model("model", "Model", null, SignHue.Neutral, R.drawable.ic_memory),
    CloseSession("close-session", "Close session", "Close", SignHue.Neutral, R.drawable.ic_power_settings_new),
    SummariseAndClose(
        "summarise-and-close",
        "Summarise and close",
        "Summarise",
        SignHue.Neutral,
        R.drawable.ic_close_fullscreen,
    ),
    ExportTranscript("export-transcript", "Export transcript", "Export", SignHue.Neutral, R.drawable.ic_download),
    FromHere("from-here", "Clone or reset from here", "From here", SignHue.Neutral, R.drawable.ic_call_split),
    FindByMeaning(
        "find-by-meaning",
        "Find by meaning, Describe it",
        null,
        SignHue.Violet,
        R.drawable.ic_auto_awesome,
        R.drawable.ic_auto_awesome_fill,
    ),
    PausePush("pause-push", "Pause notifications", null, SignHue.Rose, R.drawable.ic_notifications_off),
    Link("link", "Link", null, SignHue.Neutral, R.drawable.ic_link, R.drawable.ic_link_fill),
    NotificationsApp(
        "app:notifications",
        "Notifications",
        null,
        SignHue.Rose,
        R.drawable.ic_notifications,
        R.drawable.ic_notifications_fill,
    ),
    Desk("desk", "Desk", null, SignHue.Neutral, R.drawable.ic_keep, R.drawable.ic_keep_fill),
    Welcome("welcome", "Welcome", null, SignHue.Neutral, R.drawable.ic_waving_hand, R.drawable.ic_waving_hand_fill),
    Attach("attach", "Add to the message", null, SignHue.Neutral, R.drawable.ic_add),
    Reminder("reminder", "Reminder", null, SignHue.Sky, R.drawable.ic_notifications_active),
    Read("read", "Read", null, SignHue.Neutral, R.drawable.ic_check_circle, R.drawable.ic_check_circle_fill),
    Unread("unread", "Unread", null, SignHue.Neutral, R.drawable.ic_radio_button_unchecked),
    TemporaryNote("temporary-note", "Temporary note", null, SignHue.Neutral, R.drawable.ic_edit_note),
    PastMessages("past-messages", "Past messages", null, SignHue.Neutral, R.drawable.ic_chat),
    PastRecordings("past-recordings", "Past recordings", null, SignHue.Neutral, R.drawable.ic_voicemail),
    GrantSecrets("grant-secrets", "Grant secrets", null, SignHue.Neutral, R.drawable.ic_key),
    Restore("restore", "Restore earlier version", null, SignHue.Neutral, R.drawable.ic_replay),
    EndCall("end-call", "End call", null, SignHue.Neutral, R.drawable.ic_call_end),
    PicturesAsText("pictures-as-text", "Send pictures as text", null, SignHue.Neutral, R.drawable.ic_document_scanner),
    Unarchive("unarchive", "Unarchive", null, SignHue.Neutral, R.drawable.ic_unarchive),
    Filter("filter", "Filter", null, SignHue.Neutral, R.drawable.ic_tune),
    MoveTo("move-to", "Move to…", null, SignHue.Blue, R.drawable.ic_swap_horiz),
    TakeOff("take-off", "Take off", null, SignHue.Neutral, R.drawable.ic_close),
    GoTo("go-to", "Go to", null, SignHue.Neutral, R.drawable.ic_arrow_circle_right),
    Voices(
        "voices",
        "Voices",
        null,
        SignHue.Neutral,
        R.drawable.ic_record_voice_over,
        R.drawable.ic_record_voice_over_fill,
    ),
    Location("location", "Location", null, SignHue.Neutral, R.drawable.ic_near_me, R.drawable.ic_near_me_fill),
    Skill("skill", "Skill", null, SignHue.Neutral, R.drawable.ic_menu_book, R.drawable.ic_menu_book_fill),
    ;

    /** The colour of the sign's own hue as words and icons take it; a neutral one has the text's. */
    val tint: Color
        @Composable
        get() = hue.paiHue?.let { PaiColors.current.hue(it).text } ?: PaiColors.current.on2

    companion object {
        private val byId = entries.associateBy { it.id }

        /** Null for a thing this app has no sign of. */
        fun of(id: String): Sign? = byId[id]

        /**
         * The sign a session type wears: the one the server names, and for a server that names none, the one the
         * type's id stands for. Null leaves the type to the server's own emoji.
         */
        fun ofSessionType(
            id: String,
            sign: String?,
        ): Sign? =
            sign?.let(::of) ?: when {
                id == "ultrafast" -> Ultrafast
                id == "custom" || id == "folder" -> Folder
                id.startsWith("ns-") -> Session
                else -> null
            }
    }
}
