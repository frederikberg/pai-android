package com.frederikberg.pai.notifications

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.frederikberg.pai.contract.AlertTransition
import com.frederikberg.pai.contract.NotificationAlert
import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.notifications.NotificationFilter
import com.frederikberg.pai.kit.notifications.NotificationsState
import com.frederikberg.pai.kit.notifications.SourceChoice
import com.frederikberg.pai.ui.theme.PaiTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private fun kind(
    id: String,
    label: String,
) = NotificationKindInfo(id = id, label = label, everywhereKey = "notify_$id", inFeed = true)

private val KINDS =
    listOf(kind("sessions", "Sessions"), kind("alerts", "Alerts"), kind("todos", "Todos"), kind("reports", "Reports"))

private fun row(
    id: String,
    channel: String,
    title: String,
    read: Boolean = false,
    url: String? = null,
    session: Boolean = false,
) = PaiNotification(
    id = id,
    kind =
        when (channel) {
            "alerts" -> NotificationKind.Alert
            "todos" -> NotificationKind.Todo
            "reports" -> NotificationKind.Report
            else -> NotificationKind.Agent
        },
    channel = channel,
    title = title,
    body = "The **body** of $title.\n\nA second paragraph that explains what happened.",
    createdAt = "2026-11-20T09:31:00+00:00",
    readAt = if (read) "2026-11-20T10:00:00+00:00" else null,
    sessionId = if (session) "s1" else null,
    sessionTitle = if (session) "Plan the garden" else null,
    url = url,
    alert =
        if (channel ==
            "alerts"
        ) {
            NotificationAlert(key = "disk-full", transition = AlertTransition("raised"), active = true)
        } else {
            null
        },
)

private val ROWS =
    listOf(
        row("n1", "sessions", "Garden plan ready", session = true),
        row("n2", "todos", "Water the tomatoes", url = "/apps/todos/t/12"),
        row("n3", "reports", "Weekly summary", url = "/apps/reports/r1"),
        row("n4", "alerts", "Disk almost full"),
        row("n5", "sessions", "Train options", read = true, session = true),
    )

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xxhdpi")
class NotificationsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun callbacks() =
        NotificationsCallbacks(
            onBack = { calls += "back" },
            onOpenSettings = { calls += "settings" },
            onKind = { calls += "kind $it" },
            onSource = { calls += "source ${it.wire}" },
            onUnreadOnly = { calls += "unread $it" },
            onMarkShownRead = { calls += "mark" },
            onRefresh = { calls += "refresh" },
            onLoadMore = { calls += "more" },
            rows =
                NotificationRowCallbacks(
                    onOpen = { calls += "open ${it.id}" },
                    onToggleRead = { calls += "toggle ${it.id}" },
                ),
        )

    private fun show(
        state: NotificationsState,
        expanded: Set<String> = emptySet(),
    ) {
        compose.setContent {
            PaiTheme(dynamicColor = false) {
                NotificationsScreen(state, rememberLazyListState(), expanded, false, callbacks(), SnackbarHostState())
            }
        }
    }

    private val all =
        NotificationsState(
            rows = ROWS,
            loaded = true,
            feedKinds = KINDS,
            unread = 4,
            unreadByChannel = mapOf("sessions" to 1, "alerts" to 1, "todos" to 1, "reports" to 1),
        )

    @Test
    fun theFilterBarHasAnUnreadToggleAndOneChipPerKindWithItsCount() {
        show(all)

        compose.onRoot().captureRoboImage("build/outputs/roborazzi/notifications.png")
        compose.onNodeWithTag(NotificationsTags.UNREAD_TOGGLE).performClick()
        compose.onNodeWithTag(NotificationsTags.kind("all")).assertTextContains("4 unread", substring = true)
        // The bar scrolls sideways: the last chip is reached by scrolling to it.
        compose
            .onNodeWithTag(
                NotificationsTags.FILTER_BAR,
            ).performScrollToNode(hasTestTag(NotificationsTags.kind("reports")))
        compose.onNodeWithTag(NotificationsTags.kind("reports")).assertTextContains("1 unread", substring = true)
        compose.onNodeWithTag(NotificationsTags.kind("todos")).performClick()
        assertEquals(listOf("unread true", "kind todos"), calls)
    }

    @Test
    fun aTapOpensTheRowAndASwipeRightTogglesItsReadMarkWithoutOpeningIt() {
        show(all)

        val before = compose.onNodeWithTag(NotificationsTags.row("n1")).fetchSemanticsNode().boundsInRoot

        compose.onNodeWithTag(NotificationsTags.row("n3")).performClick()
        compose.onNodeWithTag(NotificationsTags.row("n1")).performTouchInput { swipeRight() }
        compose.onNodeWithTag(NotificationsTags.row("n5")).performTouchInput { swipeLeft() }
        assertEquals(listOf("open n3", "toggle n1"), calls)
        // The row slides back to where it was instead of leaving a band over its place.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(before, compose.onNodeWithTag(NotificationsTags.row("n1")).fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithText("Garden plan ready").assertIsDisplayed()
    }

    @Test
    fun aFilterThatHidesUnreadRowsSaysSoAndShowAllGoesBackToEveryKind() {
        show(all.copy(rows = ROWS.filter { it.channel == "reports" }, filter = NotificationFilter("reports")))

        compose.onNodeWithTag(NotificationsTags.HINT).assertExists()
        compose.onNodeWithText("3 more unread in other kinds").assertExists()
        compose.onNodeWithTag(NotificationsTags.SHOW_ALL).performClick()
        assertEquals(listOf("kind all"), calls)
    }

    @Test
    fun anEmptyListNamesTheFilterAndNothingToMarkDisablesTheButton() {
        show(
            all.copy(
                rows = emptyList(),
                filter = NotificationFilter("reports", unreadOnly = true),
                unread = 0,
                unreadByChannel = mapOf("reports" to 0),
            ),
        )

        compose.onNodeWithText("No unread reports.").assertExists()
        compose.onNodeWithTag(NotificationsTags.HINT).assertDoesNotExist()
        compose.onNodeWithTag(NotificationsTags.MARK_SHOWN).assertIsNotEnabled()
    }

    @Test
    fun theSessionsSourceChoiceShowsOnlyWhenOffered() {
        show(all.copy(filter = NotificationFilter("sessions"), offersSourceChoice = true))
        compose.onNodeWithTag(NotificationsTags.source(SourceChoice.Scheduled)).performClick()
        assertEquals(listOf("source only"), calls)
    }

    @Test
    fun aRowWithNowhereToGoOpensItsBodyInPlaceAndAGoneTargetSaysSo() {
        val gone = row("n6", "todos", "Water the tomatoes")
        show(all.copy(rows = listOf(gone)), expanded = setOf("n6"))

        compose.onNodeWithTag(NotificationsTags.GONE, useUnmergedTree = true).assertExists()
        compose.onNodeWithText("This todo was deleted.", useUnmergedTree = true).assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/notifications-expanded.png")
    }
}
