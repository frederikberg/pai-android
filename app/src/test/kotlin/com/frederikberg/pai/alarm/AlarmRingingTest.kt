package com.frederikberg.pai.alarm

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AlarmRingingTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theRingingScreenIsAnActivityTheSystemCanOpen() {
        val resolved = context.packageManager.resolveActivity(AlarmRinging.intent(context, "a1", "Wake up"), 0)
        assertNotNull("RingingActivity is not declared in the manifest", resolved)
    }

    @Test
    fun theManifestRequestsFullScreenAlerts() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertTrue(info.requestedPermissions.orEmpty().contains("android.permission.USE_FULL_SCREEN_INTENT"))
    }
}
