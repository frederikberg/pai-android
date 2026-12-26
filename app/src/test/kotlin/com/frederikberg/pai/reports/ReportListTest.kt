package com.frederikberg.pai.reports

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportKind
import com.frederikberg.pai.contract.DynamicReportsResponse
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.ReportFacets
import com.frederikberg.pai.contract.ReportKindFacets
import com.frederikberg.pai.contract.ReportOpenItems
import com.frederikberg.pai.kit.api.ReportTransferTarget
import com.frederikberg.pai.kit.reports.ReportListQuery
import com.frederikberg.pai.kit.reports.ReportListStore
import com.frederikberg.pai.kit.reports.ReportListView
import com.frederikberg.pai.kit.reports.ReportsRemote
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val COUNT = 80
private const val ODD_OFFSET = 437f

private fun report(
    number: Int,
    unread: Boolean = number % 3 == 0,
    kind: DynamicReportKind = if (number % 4 == 0) DynamicReportKind.Pai else DynamicReportKind.Session,
) = DynamicReport(
    id = "r$number",
    title = "Report number $number",
    sessionId = "s1",
    sessionTitle = "Plan the garden",
    owner = OpenItemOwner(OpenItemOwnerKind.Session, "s1", "Plan the garden", "ready"),
    kind = kind,
    family = if (kind == DynamicReportKind.Pai) "energy" else null,
    summary = "What report $number found.\nA second line the list never shows.",
    unread = unread,
    createdAt = "2026-11-%02dT09:00:00+00:00".format(28 - number % 27),
    readMinutes = 3 + number % 5,
    openItems = ReportOpenItems(decisions = number % 3, acts = number % 2),
)

private class FakeRemote(
    var reports: List<DynamicReport> = (1..COUNT).map(::report),
) : ReportsRemote {
    val queries = mutableListOf<ReportListQuery>()

    override suspend fun list(
        query: ReportListQuery,
        before: String?,
    ): DynamicReportsResponse {
        queries += query
        val shown = if (query.view == ReportListView.Unread) reports.filter { it.unread } else reports
        return DynamicReportsResponse(
            shown,
            ReportFacets(unread = reports.count { it.unread }, kinds = ReportKindFacets(session = 60, pai = 20)),
        )
    }

    override suspend fun markRead(report: DynamicReport) = report.copy(unread = false)

    override suspend fun markUnread(id: String) = reports.first { it.id == id }.copy(unread = true)

    override suspend fun markAllRead() = Unit

    override suspend fun setArchived(
        id: String,
        archived: Boolean,
    ) = reports.first { it.id == id }.copy(archived = archived)

    override suspend fun delete(id: String) = Unit

    override suspend fun transfer(
        id: String,
        target: ReportTransferTarget,
    ) = reports.first { it.id == id }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class ReportListTest {
    @get:Rule
    val compose = createComposeRule()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val remote = FakeRemote()
    private val store = ReportListStore(remote, scope)
    private lateinit var navigator: NavHostController

    @After
    fun stop() = scope.cancel()

    @Composable
    private fun App() {
        val nav = rememberNavController()
        navigator = nav
        PaiTheme {
            NavHost(nav, startDestination = "list") {
                composable("list") {
                    ReportListRoute(store, sessions = emptyList(), onBack = {}, onOpen = { nav.navigate("report/$it") })
                }
                composable("report/{id}") { Text("viewer") }
            }
        }
    }

    private fun show() {
        compose.setContent { App() }
        compose.waitUntil(5_000) { store.state.value.loaded }
        compose.waitForIdle()
    }

    /** The list's scroll position as the framework reports it: the first visible row, with the offset as its fraction. */
    private fun SemanticsNodeInteraction.scrolled(): Float =
        fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private fun topOf(id: String): Float =
        compose
            .onNodeWithTag(ReportsTags.row(id))
            .fetchSemanticsNode()
            .boundsInRoot.top

    private fun back() {
        compose.runOnUiThread { navigator.popBackStack() }
        compose.waitForIdle()
    }

    @Test
    fun backFromAReportLandsOnTheSameRowAtTheSameOffset() {
        show()
        val list = compose.onNodeWithTag(ReportsTags.LIST)
        list.performScrollToIndex(40)
        // Part way through a row, which an index alone would not catch.
        list.performTouchInput { swipeUp(startY = centerY, endY = centerY - ODD_OFFSET, durationMillis = 2_000) }
        compose.waitForIdle()
        // The screen hands its place to the store once the layout has settled.
        compose.waitUntil(5_000) { (store.viewport?.offsetPx ?: 0) > 0 }
        val place = compose.runOnUiThread { store.viewport }
        assertNotNull(place)

        val opened = place!!.reportId
        val topBefore = topOf(opened)
        compose.onNodeWithTag(ReportsTags.row(opened)).performClick()
        compose.onNodeWithText("viewer").assertIsDisplayed()

        back()
        compose.waitUntil(5_000) { !store.state.value.loading }
        compose.waitForIdle()
        assertEquals(topBefore, topOf(opened), 0f)
        assertEquals(place, compose.runOnUiThread { store.viewport })
        compose.onNodeWithTag(ReportsTags.row(opened)).assertIsDisplayed()
    }

    @Test
    fun anotherViewStartsAtTheTopNotPartWayDown() {
        show()
        compose.onNodeWithTag(ReportsTags.LIST).performScrollToIndex(30)
        compose.waitForIdle()
        // The tabs have scrolled away with the rows; the list changes the way a tap on one would.
        store.launch {
            setQuery(
                store.state.value.query
                    .copy(view = ReportListView.Unread),
            )
        }
        compose.waitUntil(5_000) { store.state.value.loaded && store.state.value.query.view == ReportListView.Unread }
        compose.waitForIdle()
        assertEquals(0f, compose.onNodeWithTag(ReportsTags.LIST).scrolled(), 0f)
    }

    @Test
    fun theListScreenshot() {
        show()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/reports_list.png")
    }
}
