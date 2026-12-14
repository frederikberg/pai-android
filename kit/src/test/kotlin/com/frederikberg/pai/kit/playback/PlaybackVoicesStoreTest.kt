@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.PlaybackVoices
import com.frederikberg.pai.kit.api.PlaybackPreferences
import com.frederikberg.pai.kit.fixtures.SessionToolsFixtures
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackVoicesStoreTest {
    private val voices =
        ContractJson.decodeFromString(
            PlaybackVoices.serializer(),
            SessionToolsFixtures.PLAYBACK_VOICES,
        )

    private class Remote(
        val voices: PlaybackVoices,
    ) : VoicesRemote {
        var prefs = PlaybackPreferences(null, 1.0)
        var refuse: ApiError? = null
        val samples = mutableListOf<String>()

        override suspend fun voices() = voices

        override suspend fun preferences() = prefs

        override suspend fun save(
            voiceId: String?,
            clearVoice: Boolean,
            speed: Double?,
        ): PlaybackPreferences {
            refuse?.let { throw it }
            prefs =
                prefs.copy(voiceId = if (clearVoice) null else voiceId ?: prefs.voiceId, speed = speed ?: prefs.speed)
            return prefs
        }

        override suspend fun sample(voiceId: String): ByteArray {
            samples += voiceId
            return byteArrayOf(1)
        }
    }

    private class Speaker : VoiceSamplePlayer {
        override var onFinished: (() -> Unit)? = null
        var playing = false

        override fun play(audio: ByteArray) {
            playing = true
        }

        override fun stop() {
            playing = false
        }
    }

    private fun TestScope.store(
        remote: Remote,
        speaker: Speaker = Speaker(),
    ) = PlaybackVoicesStore(backgroundScope + UnconfinedTestDispatcher(testScheduler), remote, speaker)

    @Test
    fun voicesOfSeveralLanguagesCarryTheirLanguageAndAStoredVoiceOutsideTheListShowsAsDefault() =
        runTest {
            val remote = Remote(voices).apply { prefs = PlaybackPreferences("fr-FR-Gone", 1.0) }
            val store = store(remote)
            store.load()
            val state = store.state.value

            assertEquals(
                listOf(
                    "Aoede, female, German (Germany)",
                    "Charon, male, German (Germany)",
                    "Aoede, female, English (United States)",
                ),
                state.options.map { it.label },
            )
            assertNull(state.pickedVoiceId)
            assertEquals("de-DE-Chirp3-HD-Aoede", state.effectiveVoiceId)
        }

    @Test
    fun aRefusedChoiceIsPutBackAndTheServersWordsAreShown() =
        runTest {
            val remote = Remote(voices)
            val store = store(remote)
            store.load()
            remote.refuse = ApiError.Detail("is not a voice of this model", 422)
            store.pickSpeed(1.5)

            assertEquals(
                1.0,
                store.state.value.preferences
                    ?.speed,
            )
            assertEquals("is not a voice of this model", store.state.value.saveError)

            remote.refuse = null
            store.pickVoice("de-DE-Chirp3-HD-Charon")
            assertEquals("de-DE-Chirp3-HD-Charon", store.state.value.pickedVoiceId)
            store.pickVoice(null)
            assertNull(remote.prefs.voiceId)
        }

    @Test
    fun tryingAVoicePlaysTheSampleAndAnotherPressStopsIt() =
        runTest {
            val remote = Remote(voices)
            val speaker = Speaker()
            val store = store(remote, speaker)
            store.load()

            store.tryVoice()
            assertEquals(listOf("de-DE-Chirp3-HD-Aoede"), remote.samples)
            assertEquals(VoiceSampleState.Playing, store.state.value.sample)

            store.tryVoice()
            assertEquals(VoiceSampleState.Idle, store.state.value.sample)
            assertEquals(false, speaker.playing)
            assertEquals(1, remote.samples.size)
        }
}
