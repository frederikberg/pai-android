@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.e2e

import com.frederikberg.pai.contract.E2EKeyRow
import com.frederikberg.pai.contract.E2EKeyUpload
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class E2EStoreTest {
    /** The server's key routes: one row per account, kept once, a different second key refused. */
    private class FakeServer : E2ERemote {
        var row: E2EKeyRow? = null
        val puts = mutableListOf<E2EKeyUpload>()

        /** The next upload is stored, but its answer never arrives. */
        var loseNextAnswer = false
        var offline = false
        var refuses = false

        override suspend fun get(): E2EKeyRow? {
            if (offline) throw ApiError.Transport("offline")
            return row
        }

        override suspend fun put(upload: E2EKeyUpload): E2EKeyRow {
            if (offline) throw ApiError.Transport("offline")
            if (refuses) throw ApiError.Detail("Not now", 403)
            puts += upload
            val existing = row
            if (existing != null && existing.kid != upload.kid) throw ApiError.Detail("You already have a key", 409)
            row = E2EKeyRow(upload.kid, upload.publicKey, upload.wrappedPrivate, "2026-12-18T10:00:00+00:00")
            if (loseNextAnswer) {
                loseNextAnswer = false
                throw ApiError.Transport("connection reset")
            }
            return row!!
        }
    }

    private fun TestScope.store(
        server: FakeServer,
        vault: E2EVault = InMemoryE2EVault(),
    ) = E2EStore(server, vault, StandardTestDispatcher(testScheduler))

    @Test
    fun aKeyWhoseUploadAnswerWasLostIsFinishedWithTheSameKey() =
        runTest {
            val server = FakeServer().apply { loseNextAnswer = true }
            val vault = InMemoryE2EVault()
            val store = store(server, vault)
            store.create()
            assertNull("not usable before the server confirmed it", store.key.value)
            assertTrue(store.state.value.unfinished)
            assertEquals(E2EProblem.Unreachable, store.state.value.problem)

            // Trying again sends the same key, and its text is shown once the server has it.
            store.create()
            assertEquals(
                "the same key went up again",
                1,
                server.puts
                    .map { it.kid }
                    .distinct()
                    .size,
            )
            val key = checkNotNull(store.key.value)
            assertEquals(server.row!!.kid, key.kid)
            assertEquals(key.text, store.state.value.justCreated)
        }

    @Test
    fun aKeyWhoseUploadLandedUnansweredIsShownAfterARestart() =
        runTest {
            val server = FakeServer().apply { loseNextAnswer = true }
            val vault = InMemoryE2EVault()
            store(server, vault).create()
            val again = store(server, vault)
            again.restore()
            again.load()
            val key = checkNotNull(again.key.value)
            assertEquals(key.text, again.state.value.justCreated)
        }

    @Test
    fun aKeyMadeOnAnotherDeviceIsEnteredHereAndAnotherAccountsKeyIsRefused() =
        runTest {
            val made = E2EKey.create()
            val upload = made.upload()
            val server =
                FakeServer().apply { row = E2EKeyRow(upload.kid, upload.publicKey, upload.wrappedPrivate) }
            val store = store(server)
            store.load()
            assertEquals(ServerKey.Exists, store.state.value.server)

            store.enter(E2EKey.create().text)
            assertEquals(E2EProblem.NotYours, store.state.value.problem)
            assertNull(store.key.value)

            store.enter("  ${made.text}\n")
            assertEquals(made.kid, store.key.value?.kid)
            assertTrue(store.state.value.onPhone)
        }

    @Test
    fun aKeptKeyThatIsNotTheAccountsIsDroppedAndOfflineTheKeptOneIsUsed() =
        runTest {
            val mine = E2EKey.create().upload()
            val server = FakeServer().apply { row = E2EKeyRow(mine.kid, mine.publicKey, mine.wrappedPrivate) }
            val other = E2EKey.create()
            val vault =
                InMemoryE2EVault(
                    other.upload().let {
                        StoredKey(B64u.encode(other.secret), it.publicKey, it.wrappedPrivate, confirmed = true)
                    },
                )
            val store = store(server.apply { offline = true }, vault)
            store.restore()
            store.load()
            assertEquals("offline, the kept key opens what it can", other.kid, store.key.value?.kid)

            server.offline = false
            store.load()
            assertNull(store.key.value)
            assertNull(vault.read())
        }

    @Test
    fun creatingWhileAnotherDeviceAlreadyMadeTheKeyKeepsNothingHere() =
        runTest {
            val first = E2EKey.create().upload()
            val server = FakeServer().apply { row = E2EKeyRow(first.kid, first.publicKey, first.wrappedPrivate) }
            val vault = InMemoryE2EVault()
            val store = store(server, vault)
            store.create()
            assertEquals(E2EProblem.AlreadyExists, store.state.value.problem)
            assertNull(store.key.value)
            assertNull(vault.read())
            assertNull(store.state.value.justCreated)
        }

    @Test
    fun aKeyTheServerRefusesAtOnceLeavesNothingToFinish() =
        runTest {
            val vault = InMemoryE2EVault()
            val store = store(FakeServer().apply { refuses = true }, vault)
            store.create()

            assertEquals(E2EProblem.Refused, store.state.value.problem)
            assertFalse(store.state.value.unfinished)
            assertNull(vault.read())
        }
}
