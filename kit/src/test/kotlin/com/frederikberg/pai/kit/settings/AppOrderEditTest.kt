package com.frederikberg.pai.kit.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppOrderEditTest {
    @Test
    fun aDragNeverPutsAFourthAppAboveTheLine() {
        val full = listOf("sessions", "todos", "alarm", "---", "usage")

        assertNull(AppOrderEdit.dragged(full, from = "usage", over = "todos"))
        assertNull(AppOrderEdit.dragged(full, from = "---", over = "usage"))
        assertEquals(
            listOf("todos", "sessions", "alarm", "---", "usage"),
            AppOrderEdit.dragged(full, from = "todos", over = "sessions"),
        )
        assertEquals(
            listOf("sessions", "todos", "---", "alarm", "usage"),
            AppOrderEdit.dragged(full, from = "---", over = "alarm"),
        )
    }

    @Test
    fun anAppAnotherDeviceHasAndThisPhoneHasNotKeepsItsSideOfTheLine() {
        val stored = listOf("sessions", "magic", "---", "todos", "weather-radar")
        val seen = listOf("todos", "sessions", "---", "alarm")

        assertEquals(
            listOf("todos", "sessions", "magic", "---", "alarm", "weather-radar"),
            AppOrderEdit.reordered(stored, seen),
        )
    }
}
