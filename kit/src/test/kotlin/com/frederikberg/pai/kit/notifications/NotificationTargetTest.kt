package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationAnchor
import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.nav.DeepLink
import com.frederikberg.pai.kit.nav.TodoPage
import org.junit.Assert.assertEquals
import org.junit.Test

private fun row(
    kind: NotificationKind,
    url: String? = null,
    sessionId: String? = null,
    anchor: Long? = null,
) = PaiNotification(
    id = "n1",
    kind = kind,
    createdAt = "2026-11-20T09:00:00+00:00",
    url = url,
    sessionId = sessionId,
    anchor = anchor?.let(::NotificationAnchor),
)

class NotificationTargetTest {
    @Test
    fun aTodoOrReportOpensItsUrlAndAGoneOneOpensItsBodyWithTheReason() {
        assertEquals(
            NotificationTarget.Link(DeepLink.Todos(null, 12)),
            NotificationTarget.of(row(NotificationKind.Todo, "/apps/todos/t/12")),
        )
        assertEquals(
            NotificationTarget.Link(DeepLink.Reports("r1")),
            NotificationTarget.of(row(NotificationKind.Report, "/apps/reports/r1")),
        )
        assertEquals(NotificationTarget.InPlace(GoneTarget.Todo), NotificationTarget.of(row(NotificationKind.Todo)))
        assertEquals(NotificationTarget.InPlace(GoneTarget.Report), NotificationTarget.of(row(NotificationKind.Report)))
        // A link this app cannot place never opens some other screen.
        assertEquals(NotificationTarget.InPlace(), NotificationTarget.of(row(NotificationKind.Todo, "/apps/unknown")))
    }

    @Test
    fun aSessionRowOpensItsSessionAtTheAnchorAndOneWithoutASessionOpensInPlace() {
        assertEquals(
            NotificationTarget.Session("s1", "n1", 42),
            NotificationTarget.of(row(NotificationKind.Agent, sessionId = "s1", anchor = 42)),
        )
        assertEquals(
            NotificationTarget.Session("s1", "n1", null),
            NotificationTarget.of(row(NotificationKind.Agent, sessionId = "s1")),
        )
        assertEquals(NotificationTarget.InPlace(), NotificationTarget.of(row(NotificationKind.Agent)))
        assertEquals(NotificationTarget.InPlace(), NotificationTarget.of(row(NotificationKind.Alert, sessionId = "s1")))
        // The Todos view and list targets a todo link can also name.
        assertEquals(
            NotificationTarget.Link(DeepLink.Todos(TodoPage.List("l1"), 3)),
            NotificationTarget.of(row(NotificationKind.Todo, "/apps/todos/l/l1?t=3")),
        )
    }
}
