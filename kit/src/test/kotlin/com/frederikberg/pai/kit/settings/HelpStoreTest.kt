package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.HelpEntry
import com.frederikberg.pai.contract.HelpSection
import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.TestServer
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.fixtures.SettingsFixtures
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RequestFactory
import com.frederikberg.pai.kit.stores.Capabilities
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a person signing in should get: the guide once per identity on this phone, a dismissal that
 * sticks, nothing remembered from a failed read, and no help about an app they cannot open here.
 */
class HelpStoreTest {
    private val server = TestServer()

    @After
    fun stop() = server.close()

    private fun store(marks: GuideMarks) =
        HelpStore(ApiClient(RequestFactory(server.baseUrl, "Test phone") { AuthMode.None }, OkHttpClient()), marks)

    @Test
    fun theGuideOpensOnceAndStaysDismissedForThatPerson() =
        runTest {
            server.script("/api/help", TestServer.json(SettingsFixtures.HELP))
            val marks = InMemoryGuideMarks()
            val first = store(marks)
            first.offerGuide("alex")
            assertTrue(first.state.value.guideShowing)
            first.dismissGuide("alex")
            assertFalse(first.state.value.guideShowing)

            val relaunched = store(marks)
            relaunched.offerGuide("alex")
            assertFalse(relaunched.state.value.guideShowing)

            relaunched.offerGuide("sam")
            assertTrue("another person signing in on this phone still gets it", relaunched.state.value.guideShowing)
            assertEquals(
                "android",
                server
                    .requestsTo("/api/help")
                    .first()
                    .url
                    .queryParameter("client"),
            )
        }

    @Test
    fun aGuideDeferredForALinkIsOfferedAgainOnALaterStart() =
        runTest {
            server.script("/api/help", TestServer.json(SettingsFixtures.HELP))
            val marks = InMemoryGuideMarks()
            val first = store(marks)
            first.offerGuide("alex") { true }
            assertFalse(first.state.value.guideShowing)

            val later = store(marks)
            later.offerGuide("alex")
            assertTrue(later.state.value.guideShowing)
        }

    @Test
    fun aFailedReadShowsNothingAndRemembersNothing() =
        runTest {
            server.script("/api/help", TestServer.jsonError(404, "Not Found"), TestServer.json(SettingsFixtures.HELP))
            val marks = InMemoryGuideMarks()
            val store = store(marks)
            store.offerGuide("alex")
            assertFalse(store.state.value.guideShowing)
            assertNotNull(store.state.value.error)

            store.offerGuide("alex")
            assertTrue(store.state.value.guideShowing)
        }

    @Test
    fun helpLeavesOutAppsThePersonCannotOpenHere() {
        val entries =
            listOf(
                HelpEntry("plain", "Plain", "No app."),
                HelpEntry("todos", "Todos", "Every person.", app = "todos"),
                HelpEntry("notes", "Notes", "Not on this phone.", app = "notes"),
            )
        val guest = Capabilities(UserRole.Guest)
        assertEquals(listOf("plain", "todos"), HelpStore.entries(entries, guest).map { it.id })
        assertEquals(listOf("plain"), HelpStore.entries(entries, Capabilities.Unknown).map { it.id })
        assertTrue(HelpStore.sections(listOf(HelpSection("apps", "Apps", "", listOf(entries[2]))), guest).isEmpty())
    }
}
