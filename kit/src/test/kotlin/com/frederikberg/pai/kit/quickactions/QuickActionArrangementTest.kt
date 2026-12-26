package com.frederikberg.pai.kit.quickactions

import com.frederikberg.pai.contract.UserRole
import com.frederikberg.pai.kit.stores.Capabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickActionArrangementTest {
    private val standard = QuickActionArrangement.Standard

    @Test
    fun aRowDraggedAcrossAHeadingChangesItsPlace() {
        val more = standard.moved("ultrafast", QuickActionArrangement.heading(Placement.More))
        assertEquals(Placement.More, more.placement("ultrafast"))
        assertEquals("ultrafast", more.more.first())

        // Dragged back up past the same heading.
        val back = more.moved("ultrafast", QuickActionArrangement.heading(Placement.More))
        assertEquals(Placement.Grid, back.placement("ultrafast"))

        val hidden = standard.moved("usage", QuickActionArrangement.heading(Placement.Hidden))
        assertEquals(Placement.Hidden, hidden.placement("usage"))
    }

    @Test
    fun anActionNeverOfferedBeforeArrivesUnderMoreAndAHiddenOneStaysHidden() {
        val stored =
            standard
                .placed("weather", Placement.Hidden)
                .let { it.copy(more = it.more - "usage", seen = it.seen - "usage") }
                .normalized()
        assertEquals(Placement.More, stored.placement("usage"))
        assertEquals(Placement.Hidden, stored.placement("weather"))
    }

    @Test
    fun ultraFastIsThereOnlyWhileTheServerOffersIt() {
        val guest = Capabilities(UserRole.Guest)
        assertFalse(QuickAction.Camera.isAvailable(guest, setOf("ns-family")))
        assertTrue(QuickAction.Camera.isAvailable(guest, setOf("ns-family", ULTRAFAST_TYPE)))
    }

    @Test
    fun aLinkTileOpensAPlaceAndNeverRunsSomething() {
        assertEquals("https://chefkoch.de/rezepte", linkAddress(" chefkoch.de/rezepte "))
        assertEquals("geo:50.7,6.1", linkAddress("geo:50.7,6.1"))
        assertNull(linkAddress("javascript:alert(1)"))
        assertNull(linkAddress("intent://scan#Intent;end"))
        assertNull(linkAddress("Rezepte"))
    }
}
