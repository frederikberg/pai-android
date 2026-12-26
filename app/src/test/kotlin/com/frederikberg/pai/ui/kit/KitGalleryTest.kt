package com.frederikberg.pai.ui.kit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.AppHeaderControls
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.recordScreen
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of the shared parts as the screens put them together, to look at after a change to one of them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class KitGalleryTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val header = AppHeaderControls(unread = 2, onApps = {}, onNotifications = {}, navigationBar = true)

    private val places =
        listOf(
            NavigationItem("home", "Home", PaiIcons.home, PaiIcons.homeFill),
            NavigationItem("sessions", "Sessions", PaiIcons.forum, PaiIcons.forumFill),
            NavigationItem("todos", "Todos", PaiIcons.checklist, PaiIcons.checklist),
        )

    @Composable
    private fun InApp(content: @Composable () -> Unit) =
        CompositionLocalProvider(LocalAppHeader provides header, content = content)

    @Test
    fun aListOfSessions() =
        compose.recordScreen("kit-list") {
            InApp {
                PaiScaffold(
                    topBar = {
                        FirstScreenBar("Sessions") {
                            AppHeaderActions(
                                before = {
                                    PaiIconButton(PaiIcons.search, "Search", {})
                                    PaiIconButton(PaiIcons.tune, "Filters", {})
                                },
                            )
                        }
                    },
                    bottomBar = { PaiNavigationBar(places, "sessions", {}) },
                    fab = { PaiFab(PaiIcons.add, "New session", {}, text = "New session") },
                ) { SessionRows() }
            }
        }

    @Composable
    private fun SessionRows() {
        val colors = PaiColors.current
        val strong = PaiType.body2.copy(fontWeight = FontWeight.SemiBold)
        Column {
            PaiRow(
                "Einkaufsliste für Sonntag",
                leading = { StateDot(colors.amber.solid) },
                second = "Waiting for you",
                secondStyle = strong.copy(color = colors.amber.text),
                value = "17:12",
                atFirstLine = true,
                onClick = {},
            )
            PaiRow(
                "Zugverbindung nach Hamburg vergleichen",
                Modifier.hairlineAbove(),
                leading = { StateDot(colors.accent) },
                second = "Working",
                secondStyle = strong.copy(color = colors.accentText),
                value = "17:05",
                atFirstLine = true,
                onClick = {},
            )
            PaiRow(
                "Gewürze für veganen Braten",
                Modifier.hairlineAbove(),
                leading = { StateDot(colors.green.solid) },
                titleIcon = PaiIcons.keepFill,
                second = "Das kannst du ganz einfach selbst mischen, am besten in einem Mörser",
                secondLines = 1,
                value = "17:00",
                atFirstLine = true,
                onClick = {},
            )
            PaiRow(
                "Brief an die Hausverwaltung",
                Modifier.hairlineAbove(),
                leading = { StateDot(colors.outline) },
                titleStyle = PaiType.row.copy(color = colors.on2),
                second = "Closed · Sehr geehrte Frau Lindner",
                value = "Yesterday",
                atFirstLine = true,
                onClick = {},
            )
            PaiRow(
                "Geburtstagskarte für Tante Renate schreiben",
                Modifier.hairlineAbove(),
                titleStyle = PaiType.row.written,
                leading = { PaiRadio(false) },
                value = "Yesterday",
                valueStyle = PaiType.meta.copy(color = colors.red.text, fontWeight = FontWeight.SemiBold),
                marks = {
                    Tag("familie", colors.fuchsia)
                    PaiIcon(PaiIcons.notifications, "Reminder", tint = colors.on3, size = 16.dp)
                    Tag("einkauf", colors.green)
                },
                atFirstLine = true,
                titleLines = 3,
                onClick = {},
            )
        }
    }

    @Test
    fun aSheetOfActions() =
        compose.recordScreen("kit-sheet") {
            InApp {
                PaiScaffold(topBar = { PushedBar("Gewürze für veganen Braten", {}) { MoreButton { } } }) { }
                PaiSheet({}, title = "Gewürze für veganen Braten", subtitle = "Done · started today 17:00") {
                    ActionTiles(
                        listOf(
                            ActionTile(PaiIcons.search, "Find", {}),
                            ActionTile(PaiIcons.keep, "Pin", {}),
                            ActionTile(PaiIcons.edit, "Rename", {}),
                            ActionTile(PaiIcons.iosShare, "Export", {}),
                        ),
                    )
                    PaiGroup(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        PaiRow(
                            "Model",
                            leading = { PaiIcon(PaiIcons.memory, null) },
                            value = "Opus",
                            opens = RowOpens.Place,
                            onClick = {},
                        )
                        PaiSwitchRow("Read replies aloud", false, {}, leading = { PaiIcon(PaiIcons.volumeUp, null) })
                        PaiSwitchRow("Send pictures as text", true, {}, leading = { PaiIcon(PaiIcons.image, null) })
                        PaiRow(
                            "Close when idle",
                            leading = { PaiIcon(PaiIcons.timer, null) },
                            value = "After 2 hours",
                            opens = RowOpens.Place,
                            onClick = {},
                        )
                        PaiRow("Copy link", leading = { PaiIcon(PaiIcons.link, null) }, onClick = {})
                    }
                    PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                        ReportProblemEntry()
                        PaiRow(
                            "Delete",
                            leading = { PaiIcon(PaiIcons.delete, null, tint = PaiColors.current.red.text) },
                            titleStyle = PaiType.row.copy(color = PaiColors.current.red.text),
                            onClick = {},
                        )
                    }
                }
            }
        }

    @Test
    fun controlsAndNotices() =
        compose.recordScreen("kit-controls") {
            InApp {
                PaiScaffold(topBar = { PushedBar("Benachrichtigungseinstellungen", {}, subtitle = "This phone") }) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChipRow {
                            PaiChip("Inbox", selected = true, onClick = {})
                            PaiChip("Unread", count = 3, onClick = {})
                            PaiChip("Last 7 days", onRemove = {})
                            PaiChip("Personal", icon = PaiIcons.person, dropdown = true, onClick = {})
                            PaiChip("Waiting for you", hue = PaiHue.Amber)
                        }
                        Column(
                            Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            PaiField(rememberTextFieldState(), "Search sessions", leadingIcon = PaiIcons.search)
                            PaiField(
                                rememberTextFieldState("Als ich die Tastatur geöffnet habe, war die Antwort weg."),
                                "What happened?",
                                label = "Your words",
                                singleLine = false,
                                minHeight = 110.dp,
                                error = "This is too long",
                                footer = { PaiChip("Dictate", icon = PaiIcons.mic, onClick = {}) },
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                PaiButton("Send", {})
                                PaiButton("Add", {}, style = PaiButtonStyle.Tonal, icon = PaiIcons.add)
                                PaiButton("Later", {}, style = PaiButtonStyle.Soft)
                                PaiButton("Skip", {}, style = PaiButtonStyle.Text)
                                PaiButton("Delete", {}, style = PaiButtonStyle.Danger)
                                PaiButton("Send", {}, enabled = false)
                            }
                            NoticeCard(
                                "The page can be read, not answered.",
                                title = "Offline",
                                icon = PaiIcons.wifiOff,
                            )
                            NoticeCard(
                                "The server did not take it.",
                                hue = PaiHue.Red,
                                action = NoticeAction("Try again") {},
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PaiCircleButton(PaiIcons.arrowUpward, "Send", {})
                                PaiCircleButton(PaiIcons.arrowUpward, "Send", {}, enabled = false)
                                IconSquare(PaiIcons.boltFill, PaiHue.Violet)
                            }
                        }
                    }
                }
            }
        }

    @Test
    fun aMenuAtItsButton() =
        compose.recordScreen(
            "kit-menu",
            prepare = { onNodeWithContentDescription("More").performClick() },
        ) {
            InApp {
                PaiScaffold(
                    topBar = {
                        FirstScreenBar("Today", leadingIcon = {
                            PaiIcon(PaiIcons.sunnyFill, null, tint = PaiColors.current.amber.solid, size = 30.dp)
                        }, onTitle = {}, count = "5") {
                            AppHeaderActions(
                                after = {
                                    MoreButton {
                                        Item("Select", PaiIcons.checkCircle) {}
                                        Item("Delete", PaiIcons.delete, danger = true) {}
                                        ReportProblem()
                                    }
                                },
                            )
                        }
                    },
                ) {
                    EmptyState(
                        PaiIcons.sunnyFill,
                        "Nothing for today",
                        "Add something or look at Upcoming.",
                        Modifier.padding(top = 120.dp),
                        hue = PaiHue.Amber,
                        action = NoticeAction("Add a todo") {},
                    )
                }
            }
        }

    @Test
    fun aQuestionBeforeSomethingFinal() =
        compose.recordScreen("kit-dialog") {
            PaiScaffold(topBar = { PushedBar("Session", {}, close = true) }) { }
            PaiDialog("Delete this session?", "This cannot be undone.", "Delete", "Keep", {}, {})
        }
}
