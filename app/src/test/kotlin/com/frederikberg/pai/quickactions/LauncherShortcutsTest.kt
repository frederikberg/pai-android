package com.frederikberg.pai.quickactions

import com.frederikberg.pai.kit.nav.DeepLink
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LauncherShortcutsTest {
    /** A link the app cannot read opens Home without a word. */
    @Test
    fun `every entry of a long press on the icon opens a place of the app`() {
        val links =
            Regex("""android:data="([^"]+)"""")
                .findAll(File("src/main/res/xml/shortcuts.xml").readText())
                .map { it.groupValues[1] }
                .toList()
        assertTrue("no entries found", links.isNotEmpty())
        links.forEach { assertNotNull(it, DeepLink.parse(it)) }
    }
}
