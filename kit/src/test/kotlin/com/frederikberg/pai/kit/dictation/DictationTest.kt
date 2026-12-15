package com.frederikberg.pai.kit.dictation

import com.frederikberg.pai.kit.drafts.InMemoryDraftLines
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
        val recordings = mutableListOf<InMemoryTakeRecording>()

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

        override fun newRecording(takeId: String) = InMemoryTakeRecording().also { recordings += it }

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
        val dictation =
            Dictation(
                scope = test.backgroundScope,
                server =
                    DictationServer(
                        UplinkDependencies(opener, ticket = { "ticket" }, now = { test.testScheduler.currentTime }),
                        transcribe = { _, wav, _ ->
                            pieces += (wav.size - 44) / 2
                            pieceWords.removeAt(0)
                        },
                    ),
                drafts = drafts,
                host = host,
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
            assertTrue(
                rig.host.recordings
                    .single()
                    .deleted,
            )
            assertTrue(rig.notes.isEmpty())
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
