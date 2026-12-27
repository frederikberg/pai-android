package com.frederikberg.pai.ui

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.R
import com.frederikberg.pai.quickactions.QuickSettingsTile
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.SignHue
import com.frederikberg.pai.ui.kit.drawn
import com.frederikberg.pai.ui.theme.PaiTokens
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Holds [Sign] to the vocabulary all clients share, and keeps the icons and names of its things from being spelled
 * out anywhere else.
 */
@RunWith(RobolectricTestRunner::class)
class SignsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val shared =
        Json.parseToJsonElement(File("../contract/src/test/resources/api-contract/signs.json").readText()).jsonObject

    private fun JsonObject.text(key: String): String? = this[key]?.takeIf { it != JsonNull }?.jsonPrimitive?.content

    private fun drawable(id: Int): String = context.resources.getResourceEntryName(id)

    @Test
    fun `the table is the shared vocabulary`() {
        val entries =
            shared
                .getValue("signs")
                .jsonArray
                .map { it.jsonObject }
                .filter { it.text("android") != null }
        assertEquals(entries.map { it.text("id") }.toSet(), Sign.entries.map { it.id }.toSet())
        entries.forEach { entry ->
            val id = entry.text("id")!!
            val sign = Sign.of(id)!!
            assertEquals(id, entry.text("name"), sign.title)
            assertEquals(id, entry.text("short"), sign.short)
            assertEquals(id, entry.text("hue"), sign.hue.id)
            val drawing = entry.text("android")!!
            if (drawing == "dot" || drawing == "ring") {
                assertEquals(id, 0, sign.icon)
            } else {
                val name = "ic_" + drawing.removePrefix("dot+").removePrefix("ic_")
                assertEquals(id, name, drawable(sign.icon))
                assertTrue("$id is filled by another glyph", drawable(sign.filled) in setOf(name, "${name}_fill"))
            }
        }
    }

    @Test
    fun `every hue is drawn in the shared pair`() {
        val hues = shared.getValue("hues").jsonObject
        assertEquals(hues.keys + "neutral", SignHue.entries.map { it.id }.toSet())

        fun hex(color: Color) = "#%06X".format(color.toArgb() and 0xFFFFFF)

        // Where the app's own measured colour is not the hue's solid: the text strength reads better there, and a
        // closed session's dot and the dark blue of words keep their own values.
        val text = setOf(SignHue.Violet, SignHue.Teal, SignHue.Indigo, SignHue.Fuchsia)
        val own = setOf(SignHue.Grey, SignHue.Neutral, SignHue.Blue400)
        SignHue.entries.filterNot { it in own }.forEach { hue ->
            listOf("light" to PaiTokens.Light, "dark" to PaiTokens.Dark).forEach { (mode, tokens) ->
                val colors = tokens.hue(hue.paiHue!!)
                val drawn =
                    when {
                        hue in text -> colors.text
                        hue == SignHue.Blue && mode == "dark" -> return@forEach
                        else -> colors.solid
                    }
                assertEquals("${hue.id} $mode", hues.getValue(hue.id).jsonObject.text(mode), hex(drawn))
            }
        }
    }

    @Test
    fun `a sign draws in its hue's colours, a neutral one in the grey of the words`() {
        assertEquals(PaiTokens.Light.grey, SignHue.Neutral.drawn(PaiTokens.Light))
        assertEquals(PaiTokens.Dark.grey, SignHue.Neutral.drawn(PaiTokens.Dark))
        assertEquals(PaiTokens.Light.amber, SignHue.Amber.drawn(PaiTokens.Light))
        assertNotEquals(PaiTokens.Light.amber, Sign.ReportProblem.hue.drawn(PaiTokens.Light))
        assertNotEquals(PaiTokens.Dark.amber, Sign.ReportProblem.hue.drawn(PaiTokens.Dark))
    }

    @Test
    fun `report a problem draws in its sign's hue, not a colour literal`() {
        val menu = File("src/main/kotlin/com/frederikberg/pai/ui/kit/PaiMenu.kt").readText()
        assertFalse("PaiMenu.kt names a colour literal", Regex("amber", RegexOption.IGNORE_CASE).containsMatchIn(menu))
        val parts = File("src/main/kotlin/com/frederikberg/pai/ui/kit/PaiParts.kt").readText()
        val entry = Regex("fun ReportProblemEntry\\(.*?\\n\\}", RegexOption.DOT_MATCHES_ALL).find(parts)?.value
        assertNotNull("ReportProblemEntry not found in PaiParts.kt", entry)
        assertFalse("the icon square names a hue literal", entry!!.contains("PaiHue.Amber"))
        assertFalse("the icon tint names a colour literal", entry.contains("amber.text"))
    }

    @Test
    fun `a session type wears the server's sign, else the one its id stands for`() {
        assertEquals(Sign.Ultrafast, Sign.ofSessionType("ultrafast", null))
        assertEquals(Sign.Folder, Sign.ofSessionType("custom", null))
        assertEquals(Sign.Session, Sign.ofSessionType("ns-anna", null))
        assertEquals(Sign.Ultrafast, Sign.ofSessionType("ultrafast", "a-sign-of-tomorrow"))
        assertEquals(Sign.Folder, Sign.ofSessionType("research", "folder"))
        assertNull(Sign.ofSessionType("research", null))
    }

    @Test
    fun `the tiles of Quick Settings are declared with the icons they are offered with`() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        QuickSettingsTile.offered(ultraFast = true).forEach { tile ->
            val declared =
                Regex("""\.${tile.service.simpleName}"[^>]*?android:icon="@drawable/(\w+)"""")
                    .find(manifest)
                    ?.groupValues
                    ?.get(1)
            assertEquals(tile.service.simpleName, drawable(tile.icon), declared)
        }
    }

    @Test
    fun `an icon of a kind, an app or a state is named in the table alone`() {
        val sources =
            File("src/main")
                .walk()
                .filter { it.extension == "kt" || it.extension == "xml" }
                .filterNot {
                    it.name == "Signs.kt" || it.name == "PaiIcons.kt" || "res/drawable" in it.path
                }.toList()
        assertTrue("no sources found", sources.any { it.name == "MainActivity.kt" })
        val offences =
            sources.flatMap { file ->
                val code = file.readLines().filterNot { it.trim().startsWith("*") || it.trim().startsWith("//") }
                code
                    .flatMap { line ->
                        ICON.findAll(line).map { it.groupValues[1].ifEmpty { snake(it.groupValues[2]) } }.toList()
                    }.filter { name ->
                        val base = name.removeSuffix("_fill")
                        (base in RESERVED || base in RETIRED) &&
                            "${file.name} $base" !in ALLOWED &&
                            file.name !in PICKERS
                    }.map { "${file.name} $it" }
            }
        assertEquals("draw these through Sign", emptyList<String>(), offences)
    }

    @Test
    fun `a thing is called by its name in the table`() {
        NAMES.forEach { (string, sign) ->
            val word = context.getString(string)
            assertTrue("\"$word\" for ${sign.id}", word == sign.title || word == sign.short)
        }
    }

    @Test
    fun `no retired name is written anywhere`() {
        val offences =
            File("src/main/res/values").listFiles().orEmpty().flatMap { file ->
                Regex("""<(?:string|item)[^>]*>([^<]*)<""")
                    .findAll(file.readText())
                    .map { it.groupValues[1] }
                    .filter { words -> RETIRED_WORDS.containsMatchIn(words) }
                    .map { "${file.name}: $it" }
                    .toList()
            }
        assertEquals(emptyList<String>(), offences)
    }

    private companion object {
        /** `R.drawable.ic_x`, `@drawable/ic_x`, or the same icon by its name in `PaiIcons`. */
        val ICON = Regex("""(?:R\.drawable\.|@drawable/)ic_(\w+)|PaiIcons\.(\w+)""")

        fun snake(name: String) = name.replace(Regex("[A-Z]|(?<=[a-z])[0-9]")) { "_" + it.value.lowercase() }

        val RESERVED =
            setOf(
                "forum",
                "hare",
                "bolt",
                "folder",
                "visibility_off",
                "group",
                "terminal",
                "calendar_clock",
                "grid_view",
                "touch_app",
                "checklist",
                "playlist_add",
                "playlist_remove",
                "notifications",
                "description",
                "inbox",
                "alarm",
                "rainy",
                "speed",
                "settings",
                "support",
                "help",
                "error",
                "warning",
                "feedback",
                "waving_hand",
                "hourglass_top",
                "memory",
            )

        /** Drawings that stood for a thing which has another one now. */
        val RETIRED =
            setOf(
                "apps",
                "article",
                "edit_square",
                "rocket_launch",
                "support_agent",
                "neurology",
                "add_task",
                "move_down",
                "mark_email_read",
                "mark_email_unread",
                "notifications_paused",
                "do_not_disturb_on",
                "send",
            )

        /** The glyphs a person picks for a list or a tag themselves are theirs, not the vocabulary's. */
        val PICKERS = setOf("TodoStyle.kt")

        /** Where a drawing stands for something that is not in the vocabulary. */
        val ALLOWED =
            setOf(
                // How fast a reply is read.
                "PlaybackSheet.kt speed",
                // The sky's own condition.
                "WeatherScreen.kt rainy",
                // A space others read too.
                "NewSessionScreen.kt group",
                // A manifest cannot name the table; the test of the tiles holds these to it.
                "AndroidManifest.xml hare",
                "AndroidManifest.xml playlist_add",
                "AndroidManifest.xml alarm",
                "AndroidManifest.xml touch_app",
            )

        val RETIRED_WORDS =
            Regex(
                """Waiting for you\b|\bHelpers?\b(?! app)|\bHorizon\b|\bDropped\b|^Drop$|Pause push|\bFeedback\b|Compact""",
            )

        val NAMES =
            mapOf(
                R.string.sessions_state_starting to Sign.Starting,
                R.string.sessions_state_working to Sign.Working,
                R.string.sessions_state_done to Sign.Done,
                R.string.sessions_state_blocked to Sign.Waiting,
                R.string.sessions_state_error to Sign.Attention,
                R.string.sessions_state_closed to Sign.Closed,
                R.string.compose_action_send_now to Sign.SendNow,
                R.string.compose_action_background to Sign.MoveToBackground,
                R.string.compose_action_undo_send to Sign.UndoSend,
                R.string.compose_action_stop to Sign.Stop,
                R.string.compose_action_camera to Sign.TakePhoto,
                R.string.compose_action_file to Sign.AddFile,
                R.string.compose_plus_read_aloud to Sign.ReadRepliesAloud,
                R.string.sessions_read_aloud to Sign.ReadRepliesAloud,
                R.string.compose_note_title to Sign.TemporaryNote,
                R.string.compose_past_messages_title to Sign.PastMessages,
                R.string.sessiontools_past_recordings_title to Sign.PastRecordings,
                R.string.settings_history_messages to Sign.PastMessages,
                R.string.settings_history_recordings to Sign.PastRecordings,
                R.string.sessiontools_dictation_start to Sign.Dictate,
                R.string.transcript_listen to Sign.Listen,
                R.string.transcript_fork_title to Sign.FromHere,
                R.string.kit_report_problem to Sign.ReportProblem,
                R.string.feedback_title to Sign.ReportProblem,
                R.string.sessions_summarise_close to Sign.SummariseAndClose,
                R.string.sessions_export to Sign.ExportTranscript,
                R.string.sessions_export_title to Sign.ExportTranscript,
                R.string.sessions_model to Sign.Model,
                R.string.sessions_new_model to Sign.Model,
                R.string.sessions_new_folder to Sign.Folder,
                R.string.compose_no_memory to Sign.NoMemory,
                R.string.sessions_pin to Sign.Pin,
                R.string.sessions_pinned to Sign.Pin,
                R.string.sessions_scheduled to Sign.Scheduled,
                R.string.app_quick_actions to Sign.QuickActions,
                R.string.quickactions_tile_quickactions to Sign.QuickActions,
                R.string.shortcut_quick_actions to Sign.QuickActions,
                R.string.app_todos to Sign.Todos,
                R.string.app_alarm to Sign.Alarm,
                R.string.app_weather to Sign.Weather,
                R.string.app_usage to Sign.Usage,
                R.string.app_reports to Sign.Reports,
                R.string.app_notifications to Sign.NotificationsApp,
                R.string.app_open_items to Sign.OpenItems,
                R.string.settings_help to Sign.Help,
                R.string.settings_voices to Sign.Voices,
                R.string.settings_location to Sign.Location,
                R.string.quickactions_session to Sign.Session,
                R.string.quickactions_ultrafast to Sign.Ultrafast,
                R.string.quickactions_tile_ultrafast to Sign.Ultrafast,
                R.string.shortcut_ultrafast to Sign.Ultrafast,
                R.string.quickactions_camera to Sign.TakePhoto,
                R.string.quickactions_new_todo to Sign.NewTodo,
                R.string.shortcut_new_todo to Sign.NewTodo,
                R.string.quickactions_goto to Sign.GoTo,
                R.string.quickactions_desk to Sign.Desk,
                R.string.quickactions_pause to Sign.PausePush,
                R.string.quickactions_pause_title to Sign.PausePush,
            )
    }
}
