package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.ClaudeAuth
import com.frederikberg.pai.contract.CredentialHealth
import com.frederikberg.pai.kit.fixtures.ComposeFixtures
import com.frederikberg.pai.kit.fixtures.FixtureInterceptor
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewSessionStoreTest {
    @Test
    fun theStoreOffersWhatTheServerListsAndAFolderStartsACustomSession() =
        runTest {
            val store =
                NewSessionStore(fixtureApi(FixtureInterceptor(ComposeFixtures.routes, ComposeFixtures.patterns)))
            store.load()
            val loaded = store.state.value as CatalogState.Loaded
            val pickers =
                NewSessionRules.pickers(
                    com.frederikberg.pai.kit.drafts
                        .DraftEntry(sessionType = "home", model = "opus"),
                    loaded.types,
                    loaded.models,
                    noMemory = false,
                )
            // Custom is reached through a folder, never offered as a bare type.
            assertEquals(listOf("ns-waltraud", "ultrafast"), pickers.types.map { it.id })
            assertEquals("opus", pickers.selectedModel)
            assertFalse(NewSessionStore.claudeUnavailable(store.claude.value))

            store.browse()
            assertEquals(
                listOf("Behörden", "Rezepte", "Reisen"),
                store.folders.value.listing
                    ?.directories,
            )
            assertEquals(listOf("/home/guest/Rezepte"), store.folders.value.favorites)
        }

    @Test
    fun aMachineThatHasNotReportedIsNotCalledSignedOut() {
        assertFalse(NewSessionStore.claudeUnavailable(ClaudeAuth(known = false, loggedIn = false)))
        assertTrue(NewSessionStore.claudeUnavailable(ClaudeAuth(known = true, health = CredentialHealth.Rejected)))
    }
}
