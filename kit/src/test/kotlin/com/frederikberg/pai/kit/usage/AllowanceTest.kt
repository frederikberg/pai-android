package com.frederikberg.pai.kit.usage

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.Usage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AllowanceTest {
    private fun state(
        usage: String,
        credit: String? = null,
    ) = UsageState(
        ContractJson.decodeFromString(Usage.serializer(), usage),
        credit = credit?.let { ContractJson.decodeFromString(GuestCredit.serializer(), it) },
    )

    private val windows =
        """"five_hour":{"utilization":88.0},"seven_day":{"utilization":92.4}"""

    private val guest =
        """"guest":{"share":{"percent":84.0,"used_percent":42.0,"limit_percent":50.0,"level":"over",
           "resets_at":"2026-11-25T09:00:00+00:00"},"plan_alert":[]}"""

    private fun month(
        percent: Double,
        state: String = "ok",
    ) = """{"enabled":true,"share":{"state":"$state","percent":$percent,"level":"on_pace",
           "resets_at":"2027-01-01T00:00:00+00:00"}}"""

    @Test
    fun noneAndAllAreOnlySaidWhenTrue() {
        assertEquals(
            listOf(0, 1, 79, 99, 100, 100),
            listOf(0.0, 0.2, 79.0, 99.6, 100.0, 312.0).map { percentUsedOf(it) },
        )
    }

    @Test
    fun aMonthSpeaksFromTheServersWarningAndNotFromANumberOfThePhones() {
        assertFalse(ultrafastAllowance(state("{}", month(95.0)).credit)!!.isMuch)
        assertTrue(ultrafastAllowance(state("{}", month(40.0, "warning")).credit)!!.isMuch)
    }

    @Test
    fun theOwnersTightestIsTheFullestWindow() {
        val tightest = state("{$windows}").tightest()!!
        assertEquals(Budget.Week, tightest.budget)
        assertEquals(92, tightest.percentUsed)
    }

    @Test
    fun aGuestsShareStandsForThePlanWindows() {
        val state = state("{$windows,$guest}", month(20.0))
        assertEquals(listOf(Budget.Ultrafast, Budget.Claude), state.allowances().map { it.budget })
        assertEquals(Budget.Claude, state.tightest()!!.budget)
    }

    @Test
    fun amongEqualsTheOneThatStopsIsNamed() {
        assertEquals(Budget.Ultrafast, state("{$guest}", month(84.0)).tightest()!!.budget)
    }

    @Test
    fun aSpentMonthIsUsedUpWhateverItsNumberSays() {
        val tightest = state("{$guest}", month(80.0, "economy")).tightest()!!
        assertEquals(100, tightest.percentUsed)
        assertTrue(tightest.isUsedUp)
    }
}
