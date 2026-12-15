package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.nav.AppEntry
import com.frederikberg.pai.kit.nav.AppOrder
import org.junit.Assert.assertEquals
import org.junit.Test

class AppOrderEditTest {
    private val entries = listOf("sessions", "todos", "alarm", "usage").map { AppEntry(it) }

    @Test
    fun movingAnAppKeepsTheLineWhereItWas() {
        val arranged = AppOrder.arrange(listOf("sessions", "todos", "---", "alarm", "usage"), entries)

        assertEquals(
            listOf("todos", "sessions", "---", "alarm", "usage"),
            AppOrderEdit.move(arranged, index = 1, up = true),
        )
        assertEquals(
            listOf("sessions", "todos", "---", "usage", "alarm"),
            AppOrderEdit.move(arranged, index = 2, up = false),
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
