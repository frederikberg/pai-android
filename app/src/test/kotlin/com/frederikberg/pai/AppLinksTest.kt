package com.frederikberg.pai

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.frederikberg.pai.kit.nav.DeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLinksTest {
    private val app = ApplicationProvider.getApplicationContext<PaiApp>()

    private fun handlers(uri: String): List<String> =
        app.packageManager
            .queryIntentActivities(
                Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addCategory(Intent.CATEGORY_BROWSABLE),
                0,
            ).map { it.activityInfo.name }

    @Test
    fun everyClaimedWebAddressReachesMainActivityAndIsOneDeepLinkReads() {
        val claimed =
            listOf(
                "https://pai.frederikberg.com/session/6f1c2d3e-0000-4000-8000-000000000001",
                "https://pai.frederikberg.com/session/6f1c2d3e-0000-4000-8000-000000000001?m=42",
                "https://pai.frederikberg.com/apps/notifications",
                "https://pai.frederikberg.com/apps/notifications?a=n1",
                "https://pai.frederikberg.com/apps/alarm",
                "https://pai.frederikberg.com/apps/weather",
                "https://pai.frederikberg.com/apps/todos",
                "https://pai.frederikberg.com/apps/todos/v/inbox?t=3",
                "https://pai.frederikberg.com/apps/todos/l/l1",
                "https://pai.frederikberg.com/apps/reports",
                "https://pai.frederikberg.com/apps/reports/r1",
            )
        for (link in claimed) {
            assertEquals(link, listOf("com.frederikberg.pai.MainActivity"), handlers(link))
            assertNotNull(link, DeepLink.parse(link))
        }
    }

    @Test
    fun pathsTheAppCannotOpenAndOtherHostsStayInTheBrowser() {
        val unclaimed =
            listOf(
                "https://pai.frederikberg.com/",
                "https://pai.frederikberg.com/apps/notes",
                "https://pai.frederikberg.com/apps/notes/abc",
                "https://pai.frederikberg.com/apps/browser/x",
                "https://pai.frederikberg.com/apps/alarms",
                "https://pai.frederikberg.com/apps/magic",
                "https://pai.frederikberg.com/api/sessions",
                "https://pai.frederikberg.com/.well-known/assetlinks.json",
                "https://example.com/session/abc",
                "http://pai.frederikberg.com/session/abc",
            )
        for (link in unclaimed) assertTrue(link, handlers(link).isEmpty())
    }
}
