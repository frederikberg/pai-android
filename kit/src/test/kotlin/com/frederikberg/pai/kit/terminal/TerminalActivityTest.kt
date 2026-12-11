package com.frederikberg.pai.kit.terminal

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalActivityTest {
    private val connected = TerminalActivity().connected(nowMs = 1_000)

    @Test
    fun nothingIsSaidAboutAConnectionThatWasNeverOpen() {
        assertEquals(TerminalActivityState.Disconnected, TerminalActivity().state(nowMs = 99_000))
    }

    @Test
    fun quietGrowsFromIdleToStalledByTimeSinceTheLastEvent() {
        assertEquals(TerminalActivityState.Receiving, connected.state(nowMs = 1_000 + 12_000))
        assertEquals(TerminalActivityState.Idle(13_000), connected.state(nowMs = 1_000 + 13_000))
        assertEquals(TerminalActivityState.Stalled(31_000), connected.state(nowMs = 1_000 + 31_000))
    }

    @Test
    fun anEventRestartsTheClockAndADisconnectForgetsIt() {
        val flowing = connected.event(nowMs = 40_000)

        assertEquals(TerminalActivityState.Receiving, flowing.state(nowMs = 41_000))
        assertEquals(TerminalActivityState.Disconnected, flowing.disconnected().state(nowMs = 41_000))
    }

    @Test
    fun reconnectingStartsFromTheNewConnectionNotTheOldEvent() {
        val again = connected.event(nowMs = 2_000).connected(nowMs = 100_000)

        assertEquals(TerminalActivityState.Receiving, again.state(nowMs = 101_000))
    }
}
