package com.frederikberg.pai.push

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.frederikberg.pai.PaiApp
import timber.log.Timber
import java.util.concurrent.TimeUnit

/**
 * Runs the registration check of Google's push path once a day, so a phone whose app is rarely opened
 * still gets its relay ticket renewed before it expires. The relay stops delivering under an expired
 * ticket and the server drops the registration then, so a person who only reacts to notifications would
 * otherwise lose push without a sign.
 */
class RelayRenewalWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val native = (applicationContext as PaiApp).currentGraph().push.native ?: return Result.success()
        native.refresh()
        Timber.i("push registration checked")
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "push-relay-renewal"

        /** Keeps one daily job, on a network; calling it again leaves the existing schedule alone. */
        fun schedule(context: Context) {
            val request =
                PeriodicWorkRequestBuilder<RelayRenewalWorker>(1, TimeUnit.DAYS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            WorkManager
                .getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
