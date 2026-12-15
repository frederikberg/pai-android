package com.frederikberg.pai.kit.reports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class ReportPagingTest {
    private fun paging(
        opened: String,
    ) = ReportPagingStore(opened, ReportPath(listOf("r1", "r2", "r3", "r4"), ReportListView.Inbox))

    @Test
    fun `a report opened without a list pages nowhere`() {
        val none = ReportPagingStore("r1", null)
        assertFalse(none.position.value.hasPath)
        assertNull(none.position.value.olderId)
        assertEquals(ReportRemoval.Exhausted, none.remove("r1"))
    }

    @Test
    fun `a report that is not on its list pages nowhere`() {
        assertFalse(ReportPagingStore("x", ReportPath(listOf("r1", "r2"), ReportListView.Inbox)).position.value.hasPath)
    }

    @Test
    fun `removing the report on screen goes on in the direction last paged, else to the other side`() {
        assertEquals(ReportRemoval.Advance("r4", ReportPagingDirection.Older), paging("r3").remove("r3"))

        val upward = paging("r3").also { it.move(ReportPagingDirection.Newer) }
        assertEquals("r2", upward.position.value.currentId)
        assertEquals(ReportRemoval.Advance("r1", ReportPagingDirection.Newer), upward.remove("r2"))

        assertEquals(ReportRemoval.Advance("r3", ReportPagingDirection.Newer), paging("r4").remove("r4"))
    }

    @Test
    fun `the last report left on the path sends the reader back to the list`() {
        val single = ReportPagingStore("r1", ReportPath(listOf("r1"), ReportListView.Inbox))
        assertEquals(ReportRemoval.Exhausted, single.remove("r1"))
    }

    @Test
    fun `a removal elsewhere changes the neighbours and an undo puts it back in its old place`() {
        val paging = paging("r3")
        assertNull(paging.remove("r4"))
        assertNull(paging.position.value.olderId)
        paging.restore("r4")
        assertEquals("r4", paging.position.value.olderId)
    }

    @Test
    fun `leaving a read report in the Unread view takes it off the path`() {
        val paging = paging("r2")
        paging.move(ReportPagingDirection.Older, dropLeft = true)
        assertEquals(listOf("r1", "r3", "r4"), paging.position.value.rows)
        assertEquals("r3", paging.position.value.currentId)
    }
}
