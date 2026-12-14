package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.kit.fixtures.SessionToolsFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackFixturesTest {
    @Test
    fun theSilentFileSurvivesTheInterceptorsStringEncodingByteForByte() {
        val wav = SessionToolsFixtures.SILENT_WAV
        assertTrue(wav.all { it.code < 0x80 })
        assertEquals(wav.length, wav.toByteArray().size)
        assertEquals("RIFF", wav.take(4))
    }
}
