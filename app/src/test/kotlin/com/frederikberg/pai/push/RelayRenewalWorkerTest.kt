package com.frederikberg.pai.push

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RelayRenewalWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theCheckIsScheduledOnceAndOnlyWhileConnected() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder().build())
        RelayRenewalWorker.schedule(context)
        RelayRenewalWorker.schedule(context)

        val infos = WorkManager.getInstance(context).getWorkInfosForUniqueWork(RelayRenewalWorker.UNIQUE_NAME).get()
        assertEquals(1, infos.size)
        assertEquals(WorkInfo.State.ENQUEUED, infos.single().state)
        assertEquals(NetworkType.CONNECTED, infos.single().constraints.requiredNetworkType)
    }

    @Test
    fun theWorkerFinishesOnAPhoneWithoutGooglePush() =
        runBlocking {
            val worker = TestListenableWorkerBuilder<RelayRenewalWorker>(context).build()
            assertEquals(ListenableWorker.Result.success(), worker.doWork())
        }
}
