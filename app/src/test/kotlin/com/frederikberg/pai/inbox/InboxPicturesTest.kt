package com.frederikberg.pai.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportKind
import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.contract.ReportFacets
import com.frederikberg.pai.contract.ReportOpenItems
import com.frederikberg.pai.kit.notifications.Arrival
import com.frederikberg.pai.kit.notifications.NotificationsState
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.openitems.OpenItemDraftState
import com.frederikberg.pai.kit.openitems.OpenItemsState
import com.frederikberg.pai.kit.reports.ReportListState
import com.frederikberg.pai.notifications.AlarmStrip
import com.frederikberg.pai.notifications.ArrivalBanner
import com.frederikberg.pai.notifications.NotificationRowCallbacks
import com.frederikberg.pai.notifications.NotificationsCallbacks
import com.frederikberg.pai.notifications.NotificationsScreen
import com.frederikberg.pai.openitems.CardActions
import com.frederikberg.pai.openitems.OpenItemLinks
import com.frederikberg.pai.openitems.OpenItemsList
import com.frederikberg.pai.openitems.QuestionCard
import com.frederikberg.pai.openitems.StripLine
import com.frederikberg.pai.reports.OpenItemsTabState
import com.frederikberg.pai.reports.ReportListCallbacks
import com.frederikberg.pai.reports.ReportListScreen
import com.frederikberg.pai.ui.recordScreen
import com.frederikberg.pai.ui.theme.PaiColors
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Pictures of the question card, the Reports tabs and the Notifications list, to be looked at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class InboxPicturesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val owner =
        OpenItemOwner(OpenItemOwnerKind.Session, "s1", "Einkaufsliste für Sonntag", "ready")

    private fun question(pick: String? = null) =
        OpenItem(
            id = "d1",
            kind = OpenItemKind.Decision,
            label = "D1",
            number = 1,
            title = "Soll der Braten ganz ohne Soja sein?",
            context = "Dann nehme ich Seitan und Pilze statt Tofu.",
            recommendation = "Ja, ohne Soja",
            options = listOf("Ja, ohne Soja", "Nein, Soja ist in Ordnung"),
            blocks = true,
            pick = pick,
            owner = owner,
            createdAt = "2026-11-20T09:00:00+00:00",
        )

    @Composable
    private fun Card(item: OpenItem) =
        QuestionCard(
            item,
            OpenItemDraftState.None,
            busy = false,
            answerable = true,
            actions = CardActions({}, {}, {}, {}, {}, {}),
        )

    @Test
    fun theQuestionCardAndTheStrip() {
        compose.recordScreen("inbox-question") {
            Column(
                Modifier.fillMaxSize().background(PaiColors.current.bg).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StripLine(listOf(question()), 0, AddToMessage.Disabled, {}, {}, {})
                Card(question(pick = "Ja, ohne Soja"))
            }
        }
    }

    @Test
    fun theOpenItemsTab() {
        compose.recordScreen("inbox-openitems") {
            ReportListScreen(
                ReportListState(loaded = true),
                rememberLazyListState(),
                reportCallbacks(),
                onFilter = {},
                openItems =
                    OpenItemsTabState(open = 1) { padding, header ->
                        OpenItemsList(
                            OpenItemsState(items = listOf(question()), loaded = true),
                            refreshing = false,
                            onRefresh = {},
                            links = OpenItemLinks({}, {}, {}),
                            card = { Card(it) },
                            padding = padding,
                            header = header,
                        )
                    },
            )
        }
    }

    @Test
    fun theReportsList() {
        val reports =
            listOf(
                report("r1", "Wochenplan für den Garten: was diese Woche gepflanzt werden sollte", true, 2),
                report("r2", "Zugverbindungen nach Hamburg", false, 0),
                report("r3", "Stromverbrauch im November", false, 0, DynamicReportKind.Pai),
            )
        compose.recordScreen("inbox-reports") {
            ReportListScreen(
                ReportListState(reports = reports, facets = ReportFacets(unread = 1), loaded = true),
                rememberLazyListState(),
                reportCallbacks(),
                onFilter = {},
                openItems = OpenItemsTabState(open = 2),
            )
        }
    }

    @Test
    fun theNotificationsList() {
        val rows =
            listOf(
                note(
                    "n1",
                    "sessions",
                    "Einkaufsliste ist fertig",
                    "Ich habe alles für sechs Personen aufgeschrieben.",
                    false,
                ),
                note(
                    "n2",
                    "todos",
                    "Blumen gießen",
                    "Fällig heute um 18 Uhr. Die Tomaten auf dem Balkon brauchen mehr Wasser als die Kräuter, " +
                        "und der Rosmarin fast gar keins.",
                    true,
                ),
                note("n3", "reminders", "Tabletten", "Abends nach dem Essen.", true),
            )
        compose.recordScreen("inbox-notifications") {
            NotificationsScreen(
                NotificationsState(rows = rows, loaded = true, unread = 1),
                rememberLazyListState(),
                emptySet(),
                false,
                NotificationsCallbacks({}, {}, {}, {}, {}, {}, {}, {}, {}, NotificationRowCallbacks({}, {})),
            )
        }
    }

    @Test
    fun theStripsOverAScreen() {
        compose.recordScreen("inbox-banner") {
            Column(Modifier.fillMaxSize().background(PaiColors.current.bg).padding(top = 64.dp)) {
                AlarmStrip("Kuchen aus dem Ofen", {}, {}, {})
                ArrivalBanner(Arrival("n1", "Einkaufsliste ist fertig"), "sessions", {}, {})
            }
        }
    }

    private fun reportCallbacks() = ReportListCallbacks({}, {}, {}, {}, {}, {}, {}, {}, {}, {})

    private fun report(
        id: String,
        title: String,
        unread: Boolean,
        questions: Int,
        kind: DynamicReportKind = DynamicReportKind.Session,
    ) = DynamicReport(
        id = id,
        title = title,
        sessionTitle = "Garten planen",
        kind = kind,
        family = "Energie".takeIf { kind == DynamicReportKind.Pai },
        unread = unread,
        createdAt = "2026-11-20T09:00:00+00:00",
        openItems = ReportOpenItems(decisions = questions),
    )

    private fun note(
        id: String,
        channel: String,
        title: String,
        body: String,
        read: Boolean,
    ) = PaiNotification(
        id = id,
        kind = NotificationKind.Agent,
        channel = channel,
        title = title,
        body = body,
        createdAt = "2026-11-20T09:31:00+00:00",
        readAt = if (read) "2026-11-20T10:00:00+00:00" else null,
    )
}
