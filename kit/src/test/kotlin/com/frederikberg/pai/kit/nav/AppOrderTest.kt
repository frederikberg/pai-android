package com.frederikberg.pai.kit.nav

import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.stores.Capabilities
import org.junit.Assert.assertEquals
import org.junit.Test

class AppOrderTest {
    private val entries = listOf("sessions", "todos", "alarm", "usage").map { AppEntry(it) }

    private fun ids(list: List<AppEntry>) = list.map { it.id }

    @Test
    fun whoArrangedNothingHasSessionsAndTodosFirst() {
        val arranged = AppOrder.arrange(emptyList(), entries)

        assertEquals(listOf("sessions", "todos"), ids(arranged.first))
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

    /** An order arranged on a device with more room keeps its line; here the fourth app goes on under More. */
    @Test
    fun onlyThreeAppsStandFirstAndTheOthersFollowInOrder() {
        val arranged = AppOrder.arrange(listOf("usage", "alarm", "todos", "sessions", "---"), entries)

        assertEquals(listOf("usage", "alarm", "todos"), ids(arranged.first))
        assertEquals(listOf("sessions"), ids(arranged.rest))
        assertEquals(4, arranged.pinned.size)
    }

    @Test
    fun aGuestSeesTheirAppsAndNobodyUnknownSeesThePersonalOnes() {
        assertEquals(
            listOf("sessions", "todos", "quick-actions", "notifications", "alarm", "weather", "usage", "reports"),
            ids(AppRegistry.listed(Capabilities(UserRole.Guest))),
        )
        assertEquals(listOf("sessions", "quick-actions", "usage"), ids(AppRegistry.listed(Capabilities.Unknown)))
    }
}
