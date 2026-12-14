package com.frederikberg.pai.kit.weather

import com.frederikberg.pai.contract.SignIn
import com.frederikberg.pai.contract.SignInKind
import com.frederikberg.pai.contract.StoredLocation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LocationDeviceStoreTest {
    private class FakeRemote : LocationDeviceRemote {
        var signIns = listOf<SignIn>()
        var picked: String? = null
        var failPick = false
        var failRead = false

        override suspend fun signIns(): List<SignIn> {
            if (failRead) throw IOException("offline")
            return signIns
        }

        override suspend fun picked() = picked

        override suspend fun pick(signInId: String?) {
            if (failPick) throw IOException("refused")
            picked = signInId
        }

        override suspend fun stored(): StoredLocation? = null
    }

    private fun signIn(
        id: String,
        kind: SignInKind = SignInKind.App,
        current: Boolean = false,
        active: Boolean = true,
    ) = SignIn(
        id = id,
        kind = kind,
        name = "Device $id",
        firstSeenAt = "2026-12-01T08:00:00+00:00",
        lastSeenAt = "2026-12-10T08:00:00+00:00",
        active = active,
        current = current,
    )

    private fun remote(vararg signIns: SignIn) = FakeRemote().also { it.signIns = signIns.toList() }

    @Test
    fun onlyActiveAppSignInsCanBePickedAndTheCurrentOneIsThisPhone() =
        runTest {
            val store =
                LocationDeviceStore(
                    remote(
                        signIn("phone", current = true),
                        signIn("browser", kind = SignInKind.Browser),
                        signIn("old", active = false),
                        signIn("tablet"),
                    ),
                )
            store.load()

            val state = store.state.value
            assertEquals(listOf("phone", "tablet"), state.devices.map { it.id })
            assertEquals(listOf(true, false), state.devices.map { it.thisPhone })
        }

    @Test
    fun usingThisPhonePicksItsOwnSignInAndStopsOnlyWhenItIsTheOnePicked() =
        runTest {
            val remote = remote(signIn("phone", current = true), signIn("tablet"))
            val store = LocationDeviceStore(remote)

            assertTrue(store.useThisPhone(true))
            assertEquals("phone", remote.picked)
            assertTrue(store.state.value.thisPhoneReports)

            remote.picked = "tablet"
            assertTrue(store.useThisPhone(false))
            assertEquals("another device's pick stays", "tablet", remote.picked)

            remote.picked = "phone"
            assertTrue(store.useThisPhone(false))
            assertNull(remote.picked)
        }

    @Test
    fun aPhoneReportsOnlyWhileItIsThePickedOne() =
        runTest {
            val remote = remote(signIn("phone", current = true), signIn("tablet"))
            val store = LocationDeviceStore(remote)

            assertFalse("nothing picked", store.reportsFromThisPhone())
            remote.picked = "tablet"
            assertFalse("another device picked", store.reportsFromThisPhone())
            remote.picked = "phone"
            assertTrue(store.reportsFromThisPhone())
        }

    @Test
    fun aPhoneThatCannotTellItsStateDoesNotReport() =
        runTest {
            val remote = remote(signIn("phone", current = true))
            remote.picked = "phone"
            remote.failRead = true

            assertFalse(LocationDeviceStore(remote).reportsFromThisPhone())
        }

    @Test
    fun aRefusedPickLeavesTheChoiceAndSaysSo() =
        runTest {
            val remote = remote(signIn("phone", current = true))
            remote.failPick = true
            val store = LocationDeviceStore(remote)

            assertFalse(store.useThisPhone(true))
            assertNull(store.state.value.pickedId)
            assertNotNull(store.state.value.error)
        }
}
