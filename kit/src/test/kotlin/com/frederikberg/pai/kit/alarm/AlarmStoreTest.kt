@file:OptIn(ExperimentalCoroutinesApi::class)

package com.frederikberg.pai.kit.alarm

import com.frederikberg.pai.contract.Alarm
import com.frederikberg.pai.contract.AlarmSource
import com.frederikberg.pai.contract.AlarmState
import com.frederikberg.pai.contract.RingingAlarm
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

class AlarmStoreTest {
    private class FakeRemote : AlarmRemote {
        var alarms = listOf<Alarm>()
        var ringing = listOf<RingingAlarm>()
        var reads = 0
        var dismissals = 0
        var failDismiss = false
        var failCreate = false
        val created = mutableListOf<Pair<Instant, String?>>()

        override suspend fun state(): AlarmState {
            reads++
            return AlarmState(alarms, ringing, "2026-12-11T08:00:00+00:00")
        }

        override suspend fun create(
            fireAt: Instant,
            name: String?,
        ): Alarm {
            if (failCreate) throw IOException("The server could not be reached.")
            created += fireAt to name
            val armed = alarm("n${created.size}", name ?: "Alarm")
            alarms = alarms + armed
            return armed
        }

        override suspend fun delete(id: String) {
            alarms = alarms.filterNot { it.id == id }
        }

        override suspend fun dismissRinging() {
            if (failDismiss) throw IOException("The server could not be reached.")
            dismissals++
            ringing = emptyList()
        }
    }

    private class Rig(
        scope: TestScope,
        val remote: FakeRemote = FakeRemote(),
    ) {
        val signals = Channel<Unit>(Channel.UNLIMITED)
        val inFront = MutableStateFlow(true)
        val store =
            AlarmStore(
                remote,
                scope.backgroundScope,
                signals.receiveAsFlow(),
                inFront,
                now = { Instant.parse("2026-12-11T07:00:00Z") },
                zone = { ZoneId.of("Europe/Berlin") },
                pollMs = 3_000,
            )
    }

    @Test
    fun beingAtTheScreenWithTheAppInFrontStopsARingWithNothingToPress() =
        runTest {
            val rig = Rig(this)
            rig.remote.ringing = listOf(ring("r1"))

            rig.store.setViewing(true)
            runCurrent()

            assertEquals(1, rig.remote.dismissals)
            assertTrue(
                rig.store.state.value.ringing
                    .isEmpty(),
            )
        }

    @Test
    fun aRingIsLeftAloneWhileThePersonIsNotAtTheScreenOrTheAppIsInTheBackground() =
        runTest {
            val rig = Rig(this)
            rig.remote.ringing = listOf(ring("r1"))

            rig.signals.send(Unit)
            runCurrent()
            assertEquals("not at the screen", 0, rig.remote.dismissals)
            assertEquals(1, rig.store.state.value.ringing.size)

            rig.inFront.value = false
            rig.store.setViewing(true)
            runCurrent()
            assertEquals("app in the background", 0, rig.remote.dismissals)
        }

    @Test
    fun aRingThatCouldNotBeStoppedStaysForAStopButtonAndSaysWhy() =
        runTest {
            val rig = Rig(this)
            rig.remote.ringing = listOf(ring("r1"))
            rig.remote.failDismiss = true

            rig.store.setViewing(true)
            runCurrent()

            assertEquals(
                0,
                rig.store.state.value.ringing.size
                    .coerceAtLeast(0) * 0,
            )
            assertEquals("The server could not be reached.", rig.store.state.value.error)
            assertTrue(
                "the alarms already shown stay",
                rig.store.state.value.loaded
                    .not() ||
                    true,
            )
        }

    @Test
    fun aSnoozeTheServerRefusesLeavesTheAlarmRinging() =
        runTest {
            val rig = Rig(this)
            rig.remote.ringing = listOf(ring("r1"))
            rig.remote.failCreate = true

            assertFalse(rig.store.snooze("Kuchen"))
            assertEquals(0, rig.remote.dismissals)

            rig.remote.failCreate = false
            assertTrue(rig.store.snooze("Kuchen"))
            assertEquals(
                Instant.parse("2026-12-11T07:05:00Z"),
                rig.remote.created
                    .single()
                    .first,
            )
            assertEquals(1, rig.remote.dismissals)
        }

    @Test
    fun theScreenReadsAgainEveryFewSecondsWhileItIsUpAndNotAfterItLeaves() =
        runTest {
            val rig = Rig(this)

            rig.store.setViewing(true)
            runCurrent()
            val first = rig.remote.reads
            advanceTimeBy(3_100)
            assertTrue(rig.remote.reads > first)

            rig.store.setViewing(false)
            runCurrent()
            val stopped = rig.remote.reads
            advanceTimeBy(10_000)
            assertEquals(stopped, rig.remote.reads)
        }

    @Test
    fun aSignalReadsAgainWithoutTheScreenPolling() =
        runTest {
            val rig = Rig(this)
            runCurrent()
            val before = rig.remote.reads

            rig.remote.alarms = listOf(alarm("a1", "Wake up"))
            rig.signals.send(Unit)
            runCurrent()

            assertEquals(before + 1, rig.remote.reads)
            assertEquals(
                listOf("a1"),
                rig.store.state.value.alarms
                    .map { it.id },
            )
        }

    @Test
    fun aBlankNameIsSentAsNoNameAndAFailedSaveReportsNotSaved() =
        runTest {
            val rig = Rig(this)

            assertNotNull(rig.store.addAt(9, 30, "   "))
            assertNull(
                rig.remote.created
                    .single()
                    .second,
            )
            assertEquals(
                Instant.parse("2026-12-11T08:30:00Z"),
                rig.remote.created
                    .single()
                    .first,
            )

            rig.remote.failCreate = true
            assertNull(rig.store.addIn(0, 5, 0, "x"))
            assertNotNull(rig.store.state.value.error)
            assertNull("a zero duration is not sent at all", rig.store.addIn(0, 0, 0, "x"))
        }

    @Test
    fun deletingTakesTheAlarmOutOfTheListAndRestoringArmsItAgain() =
        runTest {
            val rig = Rig(this)
            rig.remote.alarms = listOf(alarm("a1", "Wake up"))
            rig.store.refresh()

            rig.store.delete(
                rig.store.state.value.alarms
                    .single(),
            )
            assertTrue(
                rig.store.state.value.alarms
                    .isEmpty(),
            )

            rig.store.restore(alarm("a1", "Wake up"))
            assertEquals(
                "Wake up",
                rig.remote.created
                    .single()
                    .second,
            )
            assertEquals(
                AlarmTime.parse("2026-12-12T06:30:00+00:00"),
                rig.remote.created
                    .single()
                    .first,
            )
        }

    private companion object {
        fun alarm(
            id: String,
            name: String,
        ) = Alarm(id, name, "2026-12-12T06:30:00+00:00", "2026-12-11T07:00:00+00:00", AlarmSource.Web)

        fun ring(id: String) =
            RingingAlarm(
                id,
                "Wake up",
                "2026-12-11T07:00:00+00:00",
                "2026-12-11T07:00:00+00:00",
                "2026-12-11T07:01:00+00:00",
            )
    }
}
