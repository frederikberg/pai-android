package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class SleepStoreTest {
    private var now = Instant.parse("2026-11-20T23:00:00Z")
    private var stored: String? = null
    private var failure: ApiError? = null
    private val told = mutableListOf<JsonObject>()

    private fun store() =
        SleepStore(
            object : SleepStorage {
                override fun read() = stored

                override fun write(text: String) {
                    stored = text
                }
            },
            { choice ->
                failure?.let { throw it }
                told += choice
            },
            now = { now },
            zone = { ZoneId.of("UTC") },
        )

    private val night = SleepWindow(22 * 60, 5 * 60)

    @Test
    fun theNightCrossesMidnightAndEndsInTheMorning() =
        runTest {
            val store = store()
            store.enable(night, "1234")

            assertTrue(store.state.value.asleep)
            assertEquals(Instant.parse("2026-11-21T05:00:00Z"), store.state.value.until)
            now = Instant.parse("2026-11-21T05:00:00Z")
            store.refresh()
            assertFalse(store.state.value.asleep)
        }

    @Test
    fun aRefusalTakesTheChangeBackAndSaysWhy() =
        runTest {
            failure = ApiError.Detail("only an iPhone has a sleep window", 422)
            val store = store()

            store.enable(night, "1234")

            assertFalse(store.state.value.settings.enabled)
            assertFalse(store.state.value.asleep)
            assertEquals("only an iPhone has a sleep window", store.state.value.refusal)
            assertFalse(
                store()
                    .state.value.settings.enabled,
            )
        }

    @Test
    fun aServerOutOfReachKeepsTheWindowAndIsToldLater() =
        runTest {
            failure = ApiError.Transport("offline")
            val store = store()
            store.enable(night, "1234")
            assertTrue(store.state.value.asleep)
            assertNull(store.state.value.refusal)

            failure = null
            store.sync()

            assertEquals(1, told.size)
        }

    @Test
    fun wakingEarlyLastsUntilTheWindowEndsAndTheNextOneApplies() =
        runTest {
            val store = store()
            store.enable(night, "1234")

            store.wakeEarly()

            assertFalse(store.state.value.asleep)
            assertTrue(told.last()["sleep_skip_until"] != JsonNull)
            now = Instant.parse("2026-11-21T22:00:00Z")
            store.refresh()
            assertTrue(store.state.value.asleep)
        }

    @Test
    fun onlyTheRightPinPassesAndGuessingIsSlowedDown() =
        runTest {
            val store = store()
            store.enable(night, "1234")

            repeat(3) { assertFalse(store.check("0000")) }
            assertFalse(store.check("1234"))
            now = now.plusSeconds(2)
            assertTrue(store.check("1234"))
        }

    @Test
    fun hoursChosenWhileItIsOffAreNotTheServersBusiness() =
        runTest {
            val store = store()

            store.setWindow(SleepWindow(60, 120))

            assertTrue(told.isEmpty())
        }
}
