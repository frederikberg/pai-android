package com.frederikberg.pai.kit.drafts

import com.frederikberg.pai.contract.Draft
import com.frederikberg.pai.contract.DraftWriteResult
import com.frederikberg.pai.kit.cache.FileDiskStore
import com.frederikberg.pai.kit.composer.settle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DraftStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class FakeDrafts : DraftGateway {
        val written = mutableListOf<Pair<String, String>>()
        var version = 10L

        override suspend fun list() = emptyList<Draft>()

        override suspend fun put(
            key: String,
            entry: DraftEntry,
            deviceId: String,
        ): DraftWriteResult {
            written += key to entry.text
            return DraftWriteResult(key, ++version)
        }
    }

    @Test
    fun aRowOlderThanWhatThisPhoneWroteNeverReplacesTheText() =
        runTest {
            val gateway = FakeDrafts()
            val store = DraftStore(backgroundScope, gateway, "phone")
            store.adopt(emptyList())
            store.setText("s1", "newest words")
            settle()
            store.adopt(listOf(Draft("s1", "older words", version = 5)))
            assertEquals("newest words", store.get("s1").text)
            store.adopt(listOf(Draft("s1", "from the laptop", version = 50)))
            assertEquals("from the laptop", store.get("s1").text)
        }

    @Test
    fun anUnconfirmedEditIsNotReplacedByASync() =
        runTest {
            val store = DraftStore(backgroundScope, FakeDrafts(), "phone")
            store.setText("s1", "typing")
            store.adopt(listOf(Draft("s1", "from the laptop", version = 50)))
            assertEquals("typing", store.get("s1").text)
        }

    @Test
    fun typingSurvivesAProcessDeathBeforeTheServerConfirmedIt() =
        runTest {
            val firstProcess =
                CoroutineScope(backgroundScope.coroutineContext + SupervisorJob(backgroundScope.coroutineContext[Job]))
            val first = DraftStore(firstProcess, FakeDrafts(), "phone", disk(), io())
            first.setText("s1", "half a thought")
            // Saved before the idle write fires: the process dies inside the debounce. Its coroutines
            // end with it, so nothing of it can confirm the edit while the next process starts.
            advanceTimeByLessThanDebounce()
            firstProcess.cancel()

            val gateway = FakeDrafts()
            val second = DraftStore(backgroundScope, gateway, "phone", disk(), io())
            second.restore()
            assertEquals("half a thought", second.get("s1").text)
            second.adopt(emptyList())
            settle()
            assertEquals(listOf("s1" to "half a thought"), gateway.written)
        }

    @Test
    fun linesFromOutsideGoBelowWhatIsTyped() =
        runTest {
            val store = DraftStore(backgroundScope, FakeDrafts(), "phone")
            store.setText("s1", "Please decide:")
            val before = store.revision.value
            store.appendLines("s1", listOf("1. yes", "2. later"))
            assertEquals("Please decide:\n1. yes\n2. later", store.get("s1").text)
            // The field must re-read: the text changed from outside the keyboard.
            assertEquals(before + 1, store.revision.value)
        }

    @Test
    fun nothingIsWrittenBeforeTheFirstListingAndGoesOutAfterIt() =
        runTest {
            val gateway = FakeDrafts()
            val store = DraftStore(backgroundScope, gateway, "phone")
            store.setText("s1", "typed on the phone")
            store.flush("s1")
            settle()
            assertEquals(emptyList<Pair<String, String>>(), gateway.written)

            store.adopt(emptyList())
            settle()
            assertEquals(listOf("s1" to "typed on the phone"), gateway.written)
        }

    @Test
    fun linesAddedBeforeTheFirstListingGoOnTopOfTheTextAnotherDeviceWrote() =
        runTest {
            val gateway = FakeDrafts()
            val store = DraftStore(backgroundScope, gateway, "phone")
            store.rewriteText("s1") { "$it\nD1: yes".trim() }
            settle()

            store.adopt(listOf(Draft("s1", "Please check the logs", version = 50)))
            settle()

            assertEquals("Please check the logs\nD1: yes", store.get("s1").text)
            assertEquals(listOf("s1" to "Please check the logs\nD1: yes"), gateway.written)
        }

    @Test
    fun linesAddedBeforeTheFirstListingKeepWhatWasTypedMeanwhile() =
        runTest {
            val store = DraftStore(backgroundScope, FakeDrafts(), "phone")
            store.rewriteText("s1") { "D1: yes" }
            store.setText("s1", "D1: yes and more")

            store.adopt(listOf(Draft("s1", "from the laptop", version = 50)))

            assertEquals("D1: yes and more", store.get("s1").text)
        }

    private fun disk() = FileDiskStore(folder.root)

    private fun kotlinx.coroutines.test.TestScope.io() = StandardTestDispatcher(testScheduler)

    private fun kotlinx.coroutines.test.TestScope.advanceTimeByLessThanDebounce() {
        testScheduler.advanceTimeBy(100)
        testScheduler.runCurrent()
    }
}
