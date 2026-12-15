package com.frederikberg.pai.kit.nav

import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.stores.Capabilities
import org.junit.Assert.assertEquals
import org.junit.Test

class AppOrderTest {
    private val entries = listOf("sessions", "todos", "alarm", "usage").map { AppEntry(it) }

    private fun ids(list: List<AppEntry>) = list.map { it.id }

    @Test
    fun anEmptyOrderIsTheDefaultOrderUnpinned() {
        val arranged = AppOrder.arrange(emptyList(), entries)

        assertEquals(emptyList<String>(), ids(arranged.pinned))
        assertEquals(listOf("sessions", "todos", "alarm", "usage"), ids(arranged.all))
    }

    @Test
    fun thePinnedComeFirstThenTheNamedThenTheRest() {
        val arranged = AppOrder.arrange(listOf("usage", "notes", "---", "alarm", "usage"), entries)

        assertEquals(listOf("usage"), ids(arranged.pinned))
        assertEquals(listOf("alarm", "sessions", "todos"), ids(arranged.more))
    }

    @Test
    fun anOrderWithoutTheLinePinsWhatItNames() {
        val arranged = AppOrder.arrange(listOf("todos", "todos", "sessions"), entries)

        assertEquals(listOf("todos", "sessions"), ids(arranged.pinned))
        assertEquals(listOf("alarm", "usage"), ids(arranged.more))
    }

    @Test
    fun aGuestSeesTheirAppsAndNobodyUnknownSeesThePersonalOnes() {
        assertEquals(
            listOf("sessions", "todos", "alarm", "weather", "usage", "reports", "notifications", "open-items"),
            ids(AppRegistry.listed(Capabilities(UserRole.Guest))),
        )
        assertEquals(listOf("sessions", "usage"), ids(AppRegistry.listed(Capabilities.Unknown)))
    }
}
