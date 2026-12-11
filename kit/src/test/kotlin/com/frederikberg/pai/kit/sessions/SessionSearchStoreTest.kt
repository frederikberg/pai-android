@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.SessionSearchMode
import com.frederikberg.pai.kit.api.SessionSearchPage
import com.frederikberg.pai.kit.api.SessionsPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SessionSearchStoreTest {
    private val remote = FakeSessionsRemote()
    private val older = session("older", activity = "2026-11-01T00:00:00+00:00")
    private val newer = session("newer", activity = "2026-11-09T00:00:00+00:00")

    private fun TestScope.stores(): Pair<SessionListStore, SessionSearchStore> {
        val list = SessionListStore(remote, backgroundScope, clock = { testScheduler.currentTime })
        val now = { Instant.parse("2026-11-20T12:00:00Z") }
        val search = SessionSearchStore(remote, backgroundScope, list, now = now, zone = { ZoneOffset.UTC })
        return list to search
    }

    private fun ids(search: SessionSearchStore) =
        search.state.value.results
            .map { it.session.id }

    @Test
    fun typingWaitsForAPauseThenAsksForTextAndMeaningAndShowsTheTextMatchesNewestFirstMeanwhile() =
        runTest {
            val semantic = CompletableDeferred<SessionSearchPage>()
            remote.onSearch = { _, mode, _ ->
                if (mode == SessionSearchMode.Fuzzy) {
                    SessionSearchPage(listOf(hit(older), hit(newer)), false)
                } else {
                    semantic.await()
                }
            }
            val (_, search) = stores()
            search.updateText("tra")
            search.updateText("train")
            advanceTimeBy(200)
            assertTrue("no request while typing", remote.calls.none { it.startsWith("search") })

            advanceTimeBy(200)
            runCurrent()

            val searches = remote.calls.filter { it.startsWith("search") }
            assertEquals(listOf("search:fuzzy:train", "search:semantic:train"), searches)
            assertEquals("text matches, newest first, provisional", listOf("newer", "older"), ids(search))
            assertEquals(SemanticPhase.Searching, search.state.value.semanticStatus)

            semantic.complete(SessionSearchPage(listOf(hit(older, 1), hit(newer, 2)), false))
            runCurrent()

            assertEquals("the meaning's own order and tiers", listOf("older", "newer"), ids(search))
            assertEquals(
                listOf(1, 2),
                search.state.value.results
                    .map { it.tier },
            )
            assertEquals(SemanticPhase.Ready, search.state.value.semanticStatus)
        }

    @Test
    fun aSlowTextAnswerNeverReplacesTheMeaningThatLandedFirst() =
        runTest {
            val text = CompletableDeferred<SessionSearchPage>()
            remote.onSearch = { _, mode, _ ->
                if (mode == SessionSearchMode.Fuzzy) text.await() else SessionSearchPage(listOf(hit(older, 1)), false)
            }
            val (_, search) = stores()
            search.updateText("train")
            search.commitNow()
            runCurrent()

            text.complete(SessionSearchPage(listOf(hit(newer)), false))
            runCurrent()

            assertEquals(listOf("older"), ids(search))
        }

    @Test
    fun anIdFragmentIsNeverSentToTheServer() =
        runTest {
            val (_, search) = stores()

            search.updateText("1f3a9c20-7b")
            search.commitNow()
            advanceTimeBy(1_000)
            runCurrent()

            assertTrue(search.state.value.isIdQuery)
            assertFalse(search.state.value.isServerFiltered)
            assertTrue(remote.calls.isEmpty())
        }

    @Test
    fun anOlderSlowRequestCannotOverwriteTheNewerOne() =
        runTest {
            val slow = CompletableDeferred<SessionSearchPage>()
            remote.onSearch = { text, mode, _ ->
                when {
                    mode == SessionSearchMode.Semantic -> SessionSearchPage(emptyList(), false)
                    text == "slow" -> slow.await()
                    else -> SessionSearchPage(listOf(hit(newer)), false)
                }
            }
            val (_, search) = stores()
            search.setSemantic(false)
            search.updateText("slow")
            search.commitNow()
            runCurrent()
            search.updateText("fast")
            search.commitNow()
            runCurrent()

            slow.complete(SessionSearchPage(listOf(hit(older)), false))
            runCurrent()

            assertEquals(listOf("newer"), ids(search))
        }

    @Test
    fun aMeaningSearchTheServerCannotEmbedKeepsTheTextMatchesAndSaysSo() =
        runTest {
            remote.onSearch = { _, mode, _ ->
                if (mode == SessionSearchMode.Fuzzy) {
                    SessionSearchPage(listOf(hit(newer)), true)
                } else {
                    throw refused(503, "embedding down")
                }
            }
            val (_, search) = stores()

            search.updateText("train")
            search.commitNow()
            runCurrent()

            assertEquals(listOf("newer"), ids(search))
            assertEquals(SemanticPhase.Unavailable, search.state.value.semanticStatus)
            assertTrue("a cut result says so", search.state.value.truncated)
        }

    @Test
    fun openingTheSearchLooksAtTheLastThirtyDaysAndClosingItLeavesThatWindowBehind() =
        runTest {
            remote.first = { _, window ->
                assertEquals("2026-10-21T12:00:00.000+00:00", window?.sinceWire)
                SessionsPage(listOf(newer), null)
            }
            val (_, search) = stores()

            search.setOpen(true)
            runCurrent()
            assertEquals(TimeWindow.searchDefault, search.state.value.window)
            assertEquals(listOf("newer"), ids(search))

            search.setOpen(false)
            runCurrent()
            assertNull(search.state.value.window)
            assertTrue(
                search.state.value.results
                    .isEmpty(),
            )
        }

    @Test
    fun aWindowOfTheCallersOwnStaysWhenTheSearchCloses() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(newer), null) }
            val (_, search) = stores()
            val own = TimeWindow.Custom(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2))
            search.setWindow(own)
            search.setOpen(true)
            search.setOpen(false)

            assertEquals(own, search.state.value.window)
        }

    @Test
    fun aWindowWithoutTextBrowsesItsSessionsAPageAtATime() =
        runTest {
            remote.first = { _, _ -> SessionsPage(listOf(newer), "p2") }
            remote.next = { _, _, _ -> SessionsPage(listOf(newer, older), null) }
            val (_, search) = stores()

            search.setWindow(TimeWindow.Named(TimeWindow.Preset.Last7Days))
            runCurrent()
            assertTrue(search.state.value.hasMore)
            search.loadMore()
            runCurrent()

            assertEquals(listOf("newer", "older"), ids(search))
            assertFalse(search.state.value.hasMore)
        }

    @Test
    fun clearingTheLastFilterDropsTheResultsAndAnAnswerStillInFlight() =
        runTest {
            val slow = CompletableDeferred<SessionsPage>()
            remote.first = { _, _ -> slow.await() }
            val (_, search) = stores()
            search.setWindow(TimeWindow.Named(TimeWindow.Preset.Today))
            runCurrent()

            search.setWindow(null)
            slow.complete(SessionsPage(listOf(newer), null))
            runCurrent()

            assertTrue(
                search.state.value.results
                    .isEmpty(),
            )
            assertFalse(search.state.value.loading)
        }

    @Test
    fun aHitStaysInSyncWithTheListWhenItsRowChangesOrGoesAway() =
        runTest {
            remote.onSearch = { _, mode, _ ->
                val hits = if (mode == SessionSearchMode.Fuzzy) listOf(hit(newer), hit(older)) else emptyList()
                SessionSearchPage(hits, false)
            }
            val (list, search) = stores()
            search.setSemantic(false)
            search.updateText("x")
            search.commitNow()
            runCurrent()

            list.remember(listOf(newer))
            list.applyStatus("newer", SseStatusEvent(newer.status, displayState = DisplayState.Blocked))
            list.delete("older")
            runCurrent()

            assertEquals(listOf("newer"), ids(search))
            assertEquals(
                DisplayState.Blocked,
                search.state.value.results
                    .single()
                    .session.displayState,
            )
        }

    @Test
    fun thePresetsAndDaysResolveToTheInstantsTheServerIsAsked() {
        val now = Instant.parse("2026-11-20T12:00:00Z")

        fun bounds(window: TimeWindow) = window.bounds(now, ZoneOffset.UTC)

        assertEquals("2026-11-20T00:00:00.000+00:00", bounds(TimeWindow.Named(TimeWindow.Preset.Today)).sinceWire)
        val yesterday = bounds(TimeWindow.Named(TimeWindow.Preset.SinceYesterday))
        assertEquals("2026-11-19T00:00:00.000+00:00", yesterday.sinceWire)
        assertEquals("2026-11-13T12:00:00.000+00:00", bounds(TimeWindow.Named(TimeWindow.Preset.Last7Days)).sinceWire)
        val days = bounds(TimeWindow.Custom(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 4)))
        assertEquals("2026-11-03T00:00:00.000+00:00", days.sinceWire)
        assertEquals("both days included", "2026-11-04T23:59:59.999+00:00", days.untilWire)
    }

    @Test
    fun onlyLongHexRunsAreIdFragmentsSoShortHexWordsStaySearchText() {
        assertTrue(SessionFilter.looksLikeIdFragment("1f3a9c20-7b"))
        assertFalse(SessionFilter.looksLikeIdFragment("cafe"))
        assertFalse(SessionFilter.looksLikeIdFragment("garden plan"))
        assertTrue(SessionFilter.idMatches("9C20", session("1f3a9c20")))
        assertFalse(SessionFilter.idMatches("zzzz", session("1f3a9c20")))
    }
}
