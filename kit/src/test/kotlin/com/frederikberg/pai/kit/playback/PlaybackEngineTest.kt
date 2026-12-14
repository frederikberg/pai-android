@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.PlaybackManifest
import com.frederikberg.pai.kit.fixtures.SessionToolsFixtures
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

class PlaybackEngineTest {
    private val manifest: PlaybackManifest =
        ContractJson.decodeFromString(PlaybackManifest.serializer(), SessionToolsFixtures.PLAYBACK_MANIFEST)

    private class FakeSource(
        val manifest: PlaybackManifest,
    ) : PlaybackSource {
        val fetched = mutableListOf<Int>()
        var manifestFailure: Exception? = null
        val segmentFailures = HashMap<Int, Exception>()

        override suspend fun manifest(
            sessionId: String,
            messageId: Long,
        ): PlaybackManifest = manifestFailure?.let { throw it } ?: manifest

        override suspend fun segment(
            sessionId: String,
            messageId: Long,
            index: Int,
        ): ByteArray {
            fetched += index
            segmentFailures[index]?.let { throw it }
            return byteArrayOf(index.toByte())
        }
    }

    private class FakeOutput : PlaybackOutput {
        override var onFinished: (() -> Unit)? = null
        override var onInterrupted: (() -> Unit)? = null
        override var positionMs = 0
        var loadedIndex: Int? = null
        var playing = false
        var lastRate = 1.0
        val seeks = mutableListOf<Int>()

        override suspend fun load(
            audio: ByteArray,
            atMs: Int,
            rate: Double,
        ): Int {
            loadedIndex = audio[0].toInt()
            positionMs = atMs
            lastRate = rate
            return 30_000
        }

        override fun play() {
            playing = true
        }

        override fun pause() {
            playing = false
        }

        override fun seekTo(offsetMs: Int) {
            positionMs = offsetMs
            seeks += offsetMs
        }

        override fun setRate(rate: Double) {
            lastRate = rate
        }

        override fun clear() {
            loadedIndex = null
            playing = false
        }
    }

    private class Rig(
        val store: PlaybackStore,
        val source: FakeSource,
        val output: FakeOutput,
        val engine: PlaybackEngine,
        val notes: MutableList<Pair<String, Boolean>>,
    ) {
        val current get() = store.state.value.current
    }

    private fun TestScope.rig(manifest: PlaybackManifest): Rig {
        val store = PlaybackStore()
        val source = FakeSource(manifest)
        val output = FakeOutput()
        val notes = mutableListOf<Pair<String, Boolean>>()
        val engine = PlaybackEngine(store, source, output, backgroundScope, { m, w -> notes += m to w })
        return Rig(store, source, output, engine, notes)
    }

    @Test
    fun aReplyPlaysItsSegmentsInOrderAndIsMarkedHeardAtTheEnd() =
        runTest {
            val rig = rig(manifest)
            rig.engine.start("s", 9054, "Both halves are done.", user = true)
            assertEquals(PlaybackStatus.Playing, rig.current?.status)
            assertEquals(0, rig.output.loadedIndex)
            // The first part is measured at 30 s; the second keeps the server's estimate of 1 s.
            assertEquals(31_000, rig.current?.durationMs)

            rig.output.onFinished!!.invoke()
            runCurrent()
            assertEquals(1, rig.output.loadedIndex)
            assertEquals(30_000, rig.current?.positionMs)

            rig.output.onFinished!!.invoke()
            runCurrent()
            assertNull(rig.current)
            assertEquals(listOf(9054L), rig.store.state.value.heard)
        }

    @Test
    fun theNextPartIsFetchedBeforeTheCurrentOneEnds() =
        runTest {
            val rig = rig(manifest)
            rig.engine.start("s", 9054, "t")
            assertEquals(listOf(0), rig.source.fetched)

            rig.output.positionMs = 20_000
            advanceTimeBy(600)
            runCurrent()
            assertEquals(listOf(0, 1), rig.source.fetched)
            assertEquals(20_000, rig.current?.positionMs)
        }

    @Test
    fun aPartItsVoiceCouldNotReadIsSkippedWithOneNoticeAndPlaybackGoesOn() =
        runTest {
            val rig = rig(manifest)
            rig.source.segmentFailures[0] =
                PlaybackRefusal(502, PlaybackRefusal.PART_FAILED, "Google could not read this part aloud.")
            rig.engine.start("s", 9054, "t")

            assertEquals(1, rig.output.loadedIndex)
            assertEquals(PlaybackStatus.Playing, rig.current?.status)
            assertEquals(listOf(PlaybackEngine.SKIPPED_PART to false), rig.notes)
        }

    @Test
    fun aLimitStopsTheReplyAndSaysTheServersSentence() =
        runTest {
            val rig = rig(manifest)
            val limit = PlaybackRefusal(429, "playback_cap_reached", "It starts over at midnight.")
            rig.source.segmentFailures[0] = limit
            rig.engine.start("s", 9054, "t")

            assertEquals(PlaybackStatus.Error, rig.current?.status)
            assertEquals("It starts over at midnight.", rig.current?.notice)
            assertEquals(listOf("It starts over at midnight." to true), rig.notes)
            assertFalse(rig.output.playing)

            // Play on an errored reply asks again from the start.
            rig.source.segmentFailures.clear()
            rig.engine.toggle()
            assertEquals(PlaybackStatus.Playing, rig.current?.status)
        }

    @Test
    fun aReplyWithNothingToReadIsSaidOnlyWhenThePersonAskedForIt() =
        runTest {
            val rig = rig(manifest)
            rig.source.manifestFailure = PlaybackRefusal(404, null, "Nothing to read aloud in this message")
            rig.engine.start("s", 1, "t")
            assertNull(rig.current)
            assertTrue(rig.notes.isEmpty())

            rig.engine.start("s", 1, "t", user = true)
            assertEquals(listOf(PlaybackEngine.NOTHING_TO_READ to false), rig.notes)
        }

    @Test
    fun aSeekIntoAnotherPartLoadsThatPartAtTheOffset() =
        runTest {
            val rig = rig(manifest)
            rig.engine.start("s", 9054, "t")
            rig.engine.seekTo(30_500)
            // Part 0 measures 30 s, so 30.5 s is half a second into part 1.
            assertEquals(1, rig.output.loadedIndex)
            assertEquals(500, rig.output.positionMs)
            assertEquals(30_500, rig.current?.positionMs)

            rig.engine.seekTo(5_000)
            assertEquals(0, rig.output.loadedIndex)
            assertEquals(5_000, rig.current?.positionMs)
        }

    @Test
    fun aReplyThatArrivesWhileAnotherPlaysWaitsAndStartsWhenTheFirstEnds() =
        runTest {
            val rig = rig(manifest)
            rig.engine.start("s", 1, "first")
            rig.engine.enqueue(QueuedReply("s", 2, "second"))
            rig.engine.enqueue(QueuedReply("s", 2, "second"))
            assertEquals(
                listOf(2L),
                rig.store.state.value.queue
                    .map { it.messageId },
            )

            rig.output.onFinished!!.invoke()
            runCurrent()
            rig.output.onFinished!!.invoke()
            runCurrent()
            assertEquals(2L, rig.current?.messageId)
            assertTrue(
                rig.store.state.value.queue
                    .isEmpty(),
            )
        }

    @Test
    fun theSystemTakingTheAudioPausesAndOnlyPlayResumes() =
        runTest {
            val rig = rig(manifest)
            rig.engine.start("s", 9054, "t")
            rig.output.onInterrupted!!.invoke()
            assertEquals(PlaybackStatus.Paused, rig.current?.status)

            rig.engine.toggle()
            assertEquals(PlaybackStatus.Playing, rig.current?.status)
            assertTrue(rig.output.playing)
        }

    @Test
    fun theSpeedReachesTheOutputAndTheNextPart() =
        runTest {
            val rig = rig(manifest)
            rig.engine.start("s", 9054, "t")
            rig.engine.setSpeed(1.5)
            assertEquals(1.5, rig.output.lastRate, 0.0)
            rig.output.onFinished!!.invoke()
            runCurrent()
            assertEquals(1.5, rig.output.lastRate, 0.0)
        }
}
