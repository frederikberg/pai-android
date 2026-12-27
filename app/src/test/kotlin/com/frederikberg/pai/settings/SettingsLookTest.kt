package com.frederikberg.pai.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.HelpDocument
import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PushDeviceKind
import com.frederikberg.pai.contract.SettingKind
import com.frederikberg.pai.contract.SettingSchema
import com.frederikberg.pai.contract.SettingScope
import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.contract.WatchKey
import com.frederikberg.pai.e2e.EncryptionPage
import com.frederikberg.pai.kit.e2e.E2EState
import com.frederikberg.pai.kit.e2e.ServerKey
import com.frederikberg.pai.kit.feedback.CrashRecord
import com.frederikberg.pai.kit.fixtures.SettingsFixtures
import com.frederikberg.pai.kit.nav.AppOrder
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.settings.HelpState
import com.frederikberg.pai.kit.settings.HelpStore
import com.frederikberg.pai.kit.settings.NotificationRow
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.kit.settings.SettingsState
import com.frederikberg.pai.kit.settings.SignInsState
import com.frederikberg.pai.kit.settings.SleepSettings
import com.frederikberg.pai.kit.settings.SleepState
import com.frederikberg.pai.kit.settings.WatchKeysState
import com.frederikberg.pai.kit.stores.Capabilities
import com.frederikberg.pai.platform.ThemeChoice
import com.frederikberg.pai.start.AppOnHome
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.start.StartScreen
import com.frederikberg.pai.start.StartUiState
import com.frederikberg.pai.ui.recordScreen
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDateTime

/** Every settings page of a guest as a picture, each also scrolled to its end. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SettingsLookTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val guest = Capabilities(UserRole.Guest)
    private val me = MeResponse("waltraud@example.com", UserRole.Guest, displayName = "Waltraud Pfennigsdorf")

    private fun record(
        name: String,
        content: @Composable () -> Unit,
    ) {
        compose.recordScreen(name, content = content)
        compose.recordScreen(
            "$name-end",
            prepare = { repeat(4) { onRoot().performTouchInput { swipeUp() } } },
            content = content,
        )
    }

    @Composable
    private fun Page(
        page: SettingsPage,
        content: @Composable () -> Unit,
    ) = SettingsPageFrame(stringResource(page.title), null, {}) { content() }

    @Test
    fun list() =
        record("settings-list") {
            SettingsScreen(SettingsPage.entries, "https://pai.example.com", me, false, "0.3.0", "Auto", {}, {}, {})
        }

    @Test
    fun account() = record("settings-account") { AccountPage("https://pai.example.com", me, false, {}, {}) }

    @Test
    fun appearance() =
        record("settings-appearance") {
            AppearancePage(
                ThemeChoice.System,
                {},
                AppOrder.arrange(emptyList(), AppRegistry.listed(guest)),
                null,
                {},
                {},
            )
        }

    private fun row(
        id: String,
        label: String,
        help: String,
        mail: Boolean? = null,
        tick: Boolean = true,
    ) = NotificationRow(
        NotificationKindInfo(
            id = id,
            label = label,
            help = help,
            everywhereKey = "notify_$id",
            mailKey = mail?.let { "mail_$id" },
            reaches = listOf(PushDeviceKind.Android),
        ),
        everywhere = true,
        mail = mail,
        phoneTick = tick,
    )

    @Test
    fun notifications() =
        record("settings-notifications") {
            Page(SettingsPage.Notifications) {
                NotificationsPage(
                    rows =
                        listOf(
                            row("sessions", "Sessions", "What your agents write to you.", true),
                            row("todos", "Todos", "Nudges you set on a todo, even while you use PAI.", tick = false),
                            row("reports", "Reports", "A new PAI report in your Reports app."),
                            row("alarm", "Alarms", "An alarm ringing on your phone."),
                        ),
                    phoneKnown = true,
                    onEverywhere = { _, _ -> },
                    onPhoneTick = { _, _ -> },
                    onMail = { _, _ -> },
                    otherDevices = emptyList(),
                    pausedUntil = { null },
                    onOpenDevice = {},
                    sleepValue = "22:00 to 05:00",
                    onOpenSleep = {},
                    thisPhone = {},
                    pause = { PauseSection("Pause this phone", "While paused nothing rings here.", null, {}, {}) },
                )
            }
        }

    @Test
    fun sleep() =
        record("settings-sleep") {
            SettingsPageFrame("Sleep mode", null, {}) {
                SleepSection(
                    SleepState(SleepSettings(enabled = true), asleep = false, refusal = "Only an iPhone."),
                    SleepActions({ true }, { _, _ -> }, {}, {}, {}),
                )
            }
        }

    private fun schema(
        kind: String,
        label: String,
        help: String,
        choices: List<String>? = null,
    ) = SettingSchema(
        SettingScope.Person,
        SettingKind(kind),
        label = label,
        help = help,
        choices = choices,
        min = 1.0,
        max = 30.0,
    )

    @Test
    fun microphone() =
        record("settings-microphone") {
            Page(SettingsPage.Microphone) {
                MicrophonePage(
                    state =
                        SettingsState(
                            schema =
                                mapOf(
                                    "recording_mode" to
                                        schema(
                                            "enum",
                                            "Default recording",
                                            "When your words are written down.",
                                            listOf("live", "batch"),
                                        ),
                                    "stt_batch_pause_s" to
                                        schema("int", "Pause", "A pause this long writes down what you said so far."),
                                    "stt_language" to schema("string", "Language", ""),
                                    "stt_no_verbatim" to
                                        schema(
                                            "bool",
                                            "Drop filler words",
                                            "Leaves out filler words and false starts.",
                                        ),
                                    "stt_keyterms" to schema("string_list", "Words", "Words dictation listens for."),
                                ),
                            person =
                                JsonObject(
                                    mapOf(
                                        "recording_mode" to JsonPrimitive("batch"),
                                        "stt_keyterms" to
                                            JsonArray(listOf(JsonPrimitive("Pfennigsdorf"), JsonPrimitive("Quitten"))),
                                    ),
                                ),
                        ),
                    inputs = emptyList(),
                    chosen = null,
                    ignoreSilence = true,
                    onInput = {},
                    onIgnoreSilence = {},
                    onWrite = { _, _ -> },
                )
            }
        }

    private fun signIn(
        id: String,
        kind: String,
        name: String?,
        current: Boolean,
    ) = SignIn(
        id = id,
        kind = SignInKind(kind),
        name = name,
        firstSeenAt = "2026-11-01T09:00:00+00:00",
        lastSeenAt = "2026-11-02T09:00:00+00:00",
        active = true,
        current = current,
    )

    @Test
    fun devices() =
        record("settings-devices") {
            Page(SettingsPage.Devices) {
                DevicesPage(
                    SignInsState(
                        rows =
                            listOf(
                                signIn("a", "app", "Pixel 9", true),
                                signIn("b", "app", "Waltrauds iPad", false),
                                signIn("c", "browser", null, false),
                            ),
                    ),
                    WatchKeysState(keys = listOf(WatchKey("k", "fenix 8", "pw_a1", "2026-11-02T10:00:00+00:00"))),
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                )
            }
        }

    @Test
    fun encryption() =
        record("settings-encryption") {
            Page(SettingsPage.Encryption) {
                EncryptionPage(
                    E2EState(server = ServerKey.Exists),
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                )
            }
        }

    @Test
    fun history() =
        record("settings-history") { Page(SettingsPage.History) { HistoryPage(3, 12, {}, {}) } }

    @Test
    fun thisPhone() =
        record("settings-this-phone") {
            Page(SettingsPage.ThisPhone) {
                ThisPhonePage(
                    "0.3.0",
                    CrashRecord(
                        "java.lang.IllegalStateException",
                        "at Somewhere",
                        "0.3.0",
                        "Todos",
                        "2026-11-02T10:00:00Z",
                    ),
                    "2 Nov, 11:00",
                    false,
                    {},
                    {},
                )
            }
        }

    @Test
    fun help() {
        val document = ContractJson.decodeFromString(HelpDocument.serializer(), SettingsFixtures.HELP)
        val page: @Composable () -> Unit = {
            SettingsPageFrame("Help", null, {}) {
                HelpPage(HelpState(document = document), HelpStore.sections(document.sections, guest), {}, {})
            }
        }
        compose.recordScreen(
            "settings-help",
            prepare = { onNodeWithTag(HelpTags.entry("state-working"), useUnmergedTree = false).performClick() },
            content = page,
        )
        compose.recordScreen(
            "settings-help-end",
            prepare = { repeat(4) { onRoot().performTouchInput { swipeUp() } } },
            content = page,
        )
    }

    @Test
    fun homeWhileAsleep() =
        compose.recordScreen("settings-home-asleep") {
            StartScreen(
                StartUiState(
                    first = listOfNotNull(AppTile.of(AppRegistry.TODOS)).map { AppOnHome(it, null) },
                    rest = listOfNotNull(AppTile.of(AppRegistry.ALARM)).map { AppOnHome(it, null) },
                    now = LocalDateTime.of(2026, 11, 20, 23, 10),
                    name = "Waltraud",
                    sleepUntil = Instant.parse("2026-11-21T05:00:00Z"),
                ),
                {},
                {},
                {},
                {},
                {},
            )
        }
}
