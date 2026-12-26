package com.frederikberg.pai.kit.dictation

import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.drafts.InMemoryDraftLines
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DictationTest {
    private class Host : DictationHost {
        var onChunk: ((ShortArray) -> Unit)? = null
        var foreground: String? = null

        override fun startCapture(onChunk: (ShortArray) -> Unit): Boolean {
            this.onChunk = onChunk
            return true
        }

        override fun stopCapture() {
            onChunk = null
        }

        override fun enterForeground(draftKey: String) {
            foreground = draftKey
        }

        override fun leaveForeground() {
            foreground = null
        }

        /** [count] chunks of 100 ms of speech-loud audio, which the silence gate never withholds. */
        fun speak(count: Int) =
            repeat(count) {
                onChunk!!.invoke(
                    ShortArray(1600) {
                        if (it % 2 ==
                            0
                        ) {
                            1000
                        } else {
                            -1000
                        }
                    },
                )
            }
    }

    private class Rig(
        test: TestScope,
    ) {
        val opener = ScriptedOpener()
        val host = Host()
        val drafts = InMemoryDraftLines()
        val notes = mutableListOf<DictationNote>()

        /** Every piece sent for transcription over REST, as its sample count. */
        val pieces = mutableListOf<Int>()
        var pieceWords = mutableListOf<String>()
        var offline = false

        private fun transcribed(wav: ByteArray): String {
            if (offline) throw ApiError.Transport("away")
            pieces += (wav.size - 44) / 2
            return pieceWords.removeAt(0)
        }

        val library =
            RecordingLibrary(
                test.backgroundScope,
                InMemoryDiskStore(),
                InMemoryRecordings(),
                transcribe = { _, wav, _ -> transcribed(wav) },
                io = StandardTestDispatcher(test.testScheduler),
            )
        val dictation =
            Dictation(
                scope = test.backgroundScope,
                server =
                    DictationServer(
                        UplinkDependencies(opener, ticket = { "ticket" }, now = { test.testScheduler.currentTime }),
                        transcribe = { _, wav, _ -> transcribed(wav) },
                    ),
                drafts = drafts,
                host = host,
                recordings = library,
                notify = { notes += it },
            )

        val draft: String get() = drafts.textOf(KEY)
    }

    @Test
    fun wordsLandAfterWhatWasTypedAndAStretchLostToAnOutageIsTranscribedInPlace() =
        runTest {
            val rig = Rig(this)
            rig.drafts.type(KEY, "fix the bug")
            rig.dictation.start(KEY, "fix the bug")
            runCurrent()
            assertEquals(KEY, rig.host.foreground)

            // Audio captured before the connection answers is not lost.
            rig.host.speak(10)
            runCurrent()
            val first = rig.opener.last
            first.ready()
            runCurrent()
            assertEquals(listOf("hello", "gate"), first.sentTypes())
            assertEquals((0 until 10).map { it * 1600 }, first.frames.map { it.second })
            first.ackAll()
            first.say(
                """{"type":"transcript","take_id":null,"text":"hello world","is_final":true,"seq":0,"end_sample":16000}""",
            )
            first.say("""{"type":"transcript","take_id":null,"text":"and","is_final":false,"seq":1}""")
            runCurrent()
            assertEquals("fix the bug stt-rec: hello world and", rig.draft)

            // 25 s without a connection: the socket replays only the last 20 s, the rest is a gap.
            first.drop()
            runCurrent()
            assertEquals(DictationPhase.Reconnecting, rig.dictation.state.value.phase)
            rig.host.speak(250)
            advanceTimeBy(2_100)
            val second = rig.opener.last
            assertTrue(second !== first)
            second.ready()
            runCurrent()
            assertEquals(96_000, second.frames.first().second)
            second.ackAll()
            rig.pieceWords += "lost words"
            advanceTimeBy(3_100)
            assertEquals(listOf(80_000), rig.pieces)
            assertEquals("fix the bug stt-rec: hello world lost words", rig.draft)

            second.say(
                """{"type":"transcript","take_id":null,"text":"new words","is_final":true,"seq":0,"end_sample":416000}""",
            )
            runCurrent()
            rig.dictation.stop()
            advanceTimeBy(400)
            assertTrue(second.texts.last().contains("\"captured_samples\":416000"))
            second.say("""{"type":"take_done","take_id":"${second.takeId()}","final_seq":0,"ended":"committed"}""")
            advanceTimeBy(200)

            assertEquals("fix the bug stt-rec: hello world lost words new words", rig.draft)
            assertEquals(listOf(80_000), rig.pieces)
            assertEquals(DictationPhase.Idle, rig.dictation.state.value.phase)
            assertEquals(null, rig.host.foreground)
            val kept =
                rig.library.recordings.value
                    .single()
            assertTrue(kept.complete && kept.words.isNotEmpty())
            assertTrue(rig.notes.isEmpty())
        }

    @Test
    fun aCancelledTakeLeavesTheTypedTextAndComesBackWithUndo() =
        runTest {
            val rig = Rig(this)
            rig.drafts.type(KEY, "Milch")
            rig.dictation.start(KEY, "Milch")
            runCurrent()
            rig.host.speak(10)
            val socket = rig.opener.last
            socket.ready()
            runCurrent()
            socket.say(
                """{"type":"transcript","take_id":null,"text":"und Brot","is_final":true,"seq":0,"end_sample":16000}""",
            )
            runCurrent()
            assertEquals("Milch stt-rec: und Brot", rig.draft)

            rig.dictation.cancel()
            advanceTimeBy(500)
            assertEquals("Milch", rig.draft)
            val over = rig.dictation.ended.value!!
            assertTrue(!over.kept)

            rig.dictation.restore(over)
            assertEquals("Milch stt-rec: und Brot", rig.draft)
            assertTrue(rig.pieces.isEmpty())
        }

    @Test
    fun cancellingLeavesAnEarlierTakeOfTheSameWordsAlone() =
        runTest {
            val rig = Rig(this)
            val typed = "stt-rec: Milch und Brot"
            rig.drafts.type(KEY, typed)
            rig.dictation.start(KEY, typed)
            runCurrent()
            rig.host.speak(10)
            val socket = rig.opener.last
            socket.ready()
            runCurrent()
            socket.say("""{"type":"transcript","take_id":null,"text":"Milch","is_final":false,"seq":0}""")
            runCurrent()
            rig.dictation.cancel()
            advanceTimeBy(500)
            assertEquals(typed, rig.draft)
        }

    @Test
    fun aTakeTranscribedAfterwardsOpensNoSocketAndKeepsItsRecordingWhenTheServerIsAway() =
        runTest {
            val rig = Rig(this)
            rig.offline = true
            rig.dictation.start("a field", mode = TakeMode.Batch, writesDraft = false)
            runCurrent()
            rig.host.speak(10)
            rig.dictation.stop()
            advanceTimeBy(20_000)

            assertEquals(
                DictationNote.NoConnection,
                rig.dictation.ended.value!!
                    .problem,
            )
            val kept =
                rig.library.recordings.value
                    .single()
            assertTrue(!kept.complete && kept.samples == 16_000)

            rig.offline = false
            rig.pieceWords += "drei Eier"
            assertEquals(TranscribeResult.Words("drei Eier"), rig.library.transcribe(kept.id))
            assertTrue(
                rig.library.recordings.value
                    .single()
                    .complete,
            )
            assertEquals("", rig.draft)
        }

    @Test
    fun aSecondFieldEndsTheFirstTakeWhichKeepsItsWords() =
        runTest {
            val rig = Rig(this)
            rig.pieceWords += "erste Worte"
            val first = rig.dictation.start("one", mode = TakeMode.Batch, writesDraft = false)
            runCurrent()
            rig.host.speak(10)
            rig.dictation.start("two", mode = TakeMode.Batch, writesDraft = false)
            advanceTimeBy(1_000)

            val over = rig.dictation.ended.value!!
            assertEquals(first to "erste Worte", over.id to over.words)
            assertTrue(
                over.kept &&
                    rig.dictation.state.value
                        .isTaking("two"),
            )
        }

    @Test
    fun aRecordingWhoseProcessDiedIsThereAfterTheNextStart() =
        runTest {
            val disk = InMemoryDiskStore()
            val files = InMemoryRecordings()

            fun library() = RecordingLibrary(backgroundScope, disk, files, transcribe = { _, _, _ -> "" })
            val before = library()
            before.begin("a", "one", 1).append(ShortArray(16_000))
            before.note("a", "bis hierher")
            assertTrue(before.recordings.value.isEmpty())

            val found = library().recordings.value.single()
            assertEquals("bis hierher" to 16_000, found.words to found.samples)
            assertTrue(!found.complete)
        }

    @Test
    fun aTakeWhoseReceiptNeverCameHasItsUncommittedEndTranscribedAgain() =
        runTest {
            val rig = Rig(this)
            rig.dictation.start(KEY, "")
            runCurrent()
            rig.host.speak(20)
            val socket = rig.opener.last
            socket.ready()
            runCurrent()
            socket.ackAll()
            socket.say(
                """{"type":"transcript","take_id":null,"text":"first part","is_final":true,"seq":0,"end_sample":16000}""",
            )
            socket.say("""{"type":"transcript","take_id":null,"text":"second pa","is_final":false,"seq":1}""")
            runCurrent()
            assertEquals("stt-rec: first part second pa", rig.draft)

            rig.pieceWords += "second part"
            rig.dictation.stop()
            advanceTimeBy(400)
            socket.drop()
            advanceTimeBy(500)

            assertEquals(listOf(16_000), rig.pieces)
            assertEquals("stt-rec: first part second part", rig.draft)
            assertEquals(DictationPhase.Idle, rig.dictation.state.value.phase)
        }

    @Test
    fun aRefusedCredentialEndsTheTakeAndSaysWhy() =
        runTest {
            val rig = Rig(this)
            rig.dictation.start(KEY, "")
            runCurrent()
            val socket = rig.opener.last
            socket.say("""{"type":"notice","severity":"error","code":"auth_expired","text":"Authentication failed."}""")
            socket.drop()
            advanceTimeBy(1_000)

            assertEquals(DictationPhase.Idle, rig.dictation.state.value.phase)
            assertEquals(null, rig.host.onChunk)
            assertEquals(listOf<DictationNote>(DictationNote.Server("Authentication failed.")), rig.notes)
            assertEquals(1, rig.opener.sockets.size)
            rig.dictation.start(KEY, "")
            runCurrent()
            assertEquals("a new take starts", DictationPhase.Connecting, rig.dictation.state.value.phase)
        }

    private companion object {
        const val KEY = "00000000-0000-4000-8000-0000000000a1"
    }
}
