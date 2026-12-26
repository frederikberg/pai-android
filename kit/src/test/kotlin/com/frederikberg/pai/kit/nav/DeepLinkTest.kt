package com.frederikberg.pai.kit.nav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkTest {
    private val sid = "00000000-0000-4000-8000-0000000000a1"

    @Test
    fun appLinksNameTheirPlace() {
        assertEquals(DeepLink.Session(sid), DeepLink.parse("pai://session/$sid"))
        assertEquals(DeepLink.Session(sid), DeepLink.parse("pai:///session/$sid"))
        assertEquals(DeepLink.Notification("n1"), DeepLink.parse("pai://notification/n1"))
        assertEquals(DeepLink.Sessions, DeepLink.parse("pai://sessions"))
        assertEquals(DeepLink.CreateSession(), DeepLink.parse("PAI://createsession"))
        assertEquals(DeepLink.Notifications, DeepLink.parse("pai://notifications"))
        assertEquals(DeepLink.Reports(), DeepLink.parse("pai://reports"))
        assertEquals(DeepLink.Reports("r1"), DeepLink.parse("pai://reports/r1"))
        assertEquals(DeepLink.Alarm(), DeepLink.parse("pai://alarm"))
        assertEquals(DeepLink.Weather, DeepLink.parse("pai://weather"))
        assertEquals(DeepLink.Todos(), DeepLink.parse("pai://todos"))
    }

    @Test
    fun anAppLinkThisAppCannotPlaceIsNoLink() {
        listOf(
            "pai://oauth/callback?code=x",
            "pai://session",
            "pai://session/a/b",
            "pai://sessions/extra",
            "pai://notes",
            "pai://",
            "mailto:someone@example.com",
            "http://pai.example.com/session/$sid",
            "not a link at all",
            "session/$sid",
        ).forEach { assertNull(it, DeepLink.parse(it)) }
    }

    @Test
    fun anEscapedSlashStaysInsideTheId() {
        assertEquals(DeepLink.Reports("a/b"), DeepLink.parse("pai://reports/a%2Fb"))
        assertEquals(DeepLink.Session("a+b"), DeepLink.parse("pai://session/a+b"))
    }

    @Test
    fun aWebAddressOpensTheSameSession() {
        assertEquals(DeepLink.Session(sid), DeepLink.parse("https://pai.example.com/session/$sid"))
        assertEquals(DeepLink.Session(sid, 42), DeepLink.parse("https://pai.example.com/session/$sid?m=42"))
        assertEquals(DeepLink.Session(sid), DeepLink.parse("https://pai.example.com/session/$sid?m=-3"))
        assertEquals(DeepLink.Session(sid), DeepLink.parse("https://pai.example.com/session/$sid?m=x"))
    }

    @Test
    fun aPushPathNamesItsNotificationAndItsSession() {
        assertEquals(DeepLink.Notification("n7", sid), DeepLink.parse("/session/$sid?n=n7"))
        assertEquals(DeepLink.Notification("n8"), DeepLink.parse("/apps/notifications?a=n8"))
        assertEquals(DeepLink.Notifications, DeepLink.parse("/apps/notifications"))
    }

    @Test
    fun theAppsOfTheWebAppOpenTheirApp() {
        assertEquals(DeepLink.Alarm(), DeepLink.parse("https://pai.example.com/apps/alarm"))
        assertEquals(DeepLink.Weather, DeepLink.parse("/apps/weather"))
        assertEquals(DeepLink.Reports(), DeepLink.parse("/apps/reports"))
        assertEquals(DeepLink.Reports("r9"), DeepLink.parse("/apps/reports/r9"))
        assertNull(DeepLink.parse("/apps/notes"))
        assertNull(DeepLink.parse("/apps/alarm/extra"))
        assertNull(DeepLink.parse("/somewhere/else"))
    }

    @Test
    fun aTodosPathOpensItsPageAndItsTodo() {
        assertEquals(DeepLink.Todos(), DeepLink.parse("/apps/todos"))
        assertEquals(DeepLink.Todos(null, 12), DeepLink.parse("/apps/todos/t/12"))
        assertEquals(DeepLink.Todos(TodoPage.View("today"), null), DeepLink.parse("/apps/todos/v/today"))
        assertEquals(
            DeepLink.Todos(TodoPage.List("l1"), 3),
            DeepLink.parse("https://pai.example.com/apps/todos/l/l1?t=3"),
        )
        assertEquals(DeepLink.Todos(null, 4), DeepLink.parse("/apps/todos/search?t=4"))
        assertEquals(DeepLink.Todos(), DeepLink.parse("/apps/todos/t/zero"))
        assertEquals(DeepLink.Todos(TodoPage.Calendar), DeepLink.parse("/apps/todos/settings/calendar"))
        assertEquals(DeepLink.Todos(), DeepLink.parse("/apps/todos/settings/lists"))
    }

    @Test
    fun aLinkOpensOnePartOfAnApp() {
        assertEquals(DeepLink.CreateSession("ultrafast"), DeepLink.parse("pai://createsession/ultrafast"))
        assertEquals(DeepLink.Todos(door = TodoDoor.Add), DeepLink.parse("pai://todos/add"))
        assertEquals(DeepLink.Todos(door = TodoDoor.Desk), DeepLink.parse("pai://todos/desk"))
        assertEquals(DeepLink.Todos(TodoPage.View("a/b")), DeepLink.parse("pai://todos/v/a%2Fb"))
        assertEquals(DeepLink.Alarm(create = true), DeepLink.parse("pai://alarm/new"))
        assertEquals(DeepLink.QuickActions(), DeepLink.parse("pai://quickactions"))
        assertEquals(DeepLink.QuickActions(camera = true), DeepLink.parse("pai://quickactions/camera"))
    }

    @Test
    fun aPartTheAppDoesNotHaveIsNoLink() {
        listOf("pai://todos/nope", "pai://todos/v", "pai://todos/t/zero", "pai://alarm/old", "pai://createsession/a/b")
            .forEach { assertNull(it, DeepLink.parse(it)) }
    }
}
