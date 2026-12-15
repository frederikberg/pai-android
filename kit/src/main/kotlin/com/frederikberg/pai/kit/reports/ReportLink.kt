package com.frederikberg.pai.kit.reports

import java.net.URI
import java.net.URISyntaxException

/**
 * A link into one report of this server's Reports app: `https://<server host>/apps/reports/<id>`, which is what
 * an agent puts in its reply. A link to any other host is an ordinary external link.
 */
object ReportLink {
    private val id = Regex("[A-Za-z0-9-]{1,64}")

    /** The report [link] names when it is an https link into the app of [serverUrl], else null. */
    fun reportId(
        link: String,
        serverUrl: String,
    ): String? {
        val uri =
            try {
                URI(link.trim())
            } catch (error: URISyntaxException) {
                return null
            }
        val host = uri.host?.lowercase() ?: return null
        if (uri.scheme?.lowercase() != "https" || host != hostOf(serverUrl)) return null
        val segments =
            uri.rawPath
                .orEmpty()
                .split('/')
                .filter { it.isNotEmpty() }
        if (segments.size != 3 || segments[0] != "apps" || segments[1] != "reports") return null
        return segments[2].takeIf { id.matches(it) }
    }

    private fun hostOf(serverUrl: String): String? =
        try {
            URI(serverUrl.trim()).host?.lowercase()
        } catch (error: URISyntaxException) {
            null
        }
}
