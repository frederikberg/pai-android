package com.frederikberg.pai.kit.api

import okio.Buffer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposeRequestsTest {
    private val recording = RecordingApi()

    @Test
    fun aSendNamesWhatTheComposerHadSeenSoTheServerClearsOnlyThat() {
        val request =
            recording.call {
                postMessage(
                    "m1",
                    "hi",
                    sessionId = SAMPLE_SESSION_ID,
                    supersededDraftAttachmentIds = listOf("u1"),
                    draftVersion = 12,
                    seenMessageId = 345,
                )
            }
        val form = Buffer().also { request.body!!.writeTo(it) }.readUtf8()
        for ((name, value) in listOf(
            "draft_version" to "12",
            "seen_message_id" to "345",
            "superseded_draft_attachment_ids" to "u1",
        )) {
            assertTrue(name, Regex("name=\"$name\"\\r\\n(?:[^\\r\\n]+\\r\\n)*\\r\\n$value\\r\\n").containsMatchIn(form))
        }
    }

    @Test
    fun theClientModeTravelsOnlyWhenOneIsGiven() {
        fun form(clientMode: String?) =
            Buffer()
                .also { sink ->
                    recording
                        .call { postMessage("m1", "hi", sessionId = SAMPLE_SESSION_ID, clientMode = clientMode) }
                        .body!!
                        .writeTo(sink)
                }.readUtf8()

        assertTrue(
            Regex(
                "name=\"client_mode\"\\r\\n(?:[^\\r\\n]+\\r\\n)*\\r\\nplayback\\r\\n",
            ).containsMatchIn(form(CLIENT_MODE_PLAYBACK)),
        )
        assertFalse(form(null).contains("client_mode"))
    }
}
