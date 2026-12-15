package com.frederikberg.pai.kit.reports

import java.net.URI
import java.net.URISyntaxException

/**
 * What a report's web view allows. The page is an agent's HTML, and an agent can be steered by what it
 * read, so the page runs with none of the app's powers:
 *
 * - The app fetches the page with its token and loads the string with no base URL, so the page's origin
 *   is opaque: it has no storage, and the token is nowhere a script can reach.
 * - [harden] gives the page the same content policy the server's own response header carries, which the
 *   string load loses, so scripts cannot open a connection of any kind.
 * - [allowsRequest] refuses every network load but the template's font hosts.
 * - [decide] lets a link out of the page only as a tapped link the reader confirms.
 *
 * The only way from the page to the app is [ReportProtocol], parsed by the one function that treats
 * everything as untrusted.
 */
object ReportSandbox {
    private val fontHosts = setOf("fonts.googleapis.com", "fonts.gstatic.com")

    /** The name the native bridge answers to; the page's `window.webkit.messageHandlers.paiReport` posts through it. */
    const val BRIDGE = "PaiReportBridge"

    private const val POLICY =
        "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline' https://fonts.googleapis.com; " +
            "font-src https://fonts.gstatic.com; img-src data: blob:; connect-src 'none'; " +
            "form-action 'none'; base-uri 'none'"

    /**
     * The policy and the handler the report kit looks for when it has no parent frame, placed first in the
     * page's head so nothing of the page's own runs before either.
     */
    private const val PREAMBLE =
        "<meta http-equiv=\"Content-Security-Policy\" content=\"$POLICY\">" +
            "<script>window.webkit={messageHandlers:{paiReport:{postMessage:function(m){$BRIDGE.post(String(m))}}}};</script>"

    private val head = Regex("<head(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
    private val root = Regex("<html(\\s[^>]*)?>", RegexOption.IGNORE_CASE)
    private val doctype = Regex("<!doctype[^>]*>", RegexOption.IGNORE_CASE)

    /** [html] with [PREAMBLE] after its head tag, else its html tag, else its doctype, else in front. */
    fun harden(html: String): String {
        val at = (head.find(html) ?: root.find(html) ?: doctype.find(html))?.range?.last?.plus(1) ?: 0
        return html.substring(0, at) + PREAMBLE + html.substring(at)
    }

    /** What to do with a navigation the page asks for. */
    sealed interface Navigation {
        /** The page's own load and an in-page `#anchor`. */
        data object Allow : Navigation

        /** Ask the reader, then open outside the app. */
        data class ConfirmOpening(
            val url: String,
        ) : Navigation

        data object Cancel : Navigation
    }

    /** [isTappedLink] is whether a person's tap on a link started it, not a script or a redirect. */
    fun decide(
        url: String?,
        isTappedLink: Boolean,
    ): Navigation {
        if (url == null) return Navigation.Allow
        val scheme = schemeOf(url) ?: return Navigation.Cancel
        if (scheme == "about") return Navigation.Allow
        if ((scheme == "http" || scheme == "https") && isTappedLink) return Navigation.ConfirmOpening(url)
        return Navigation.Cancel
    }

    /** Whether a request the page makes may go out: no network load but the font hosts over https; inline `data:`, `blob:` and `about:` are no network. */
    fun allowsRequest(url: String): Boolean {
        val uri =
            try {
                URI(url)
            } catch (error: URISyntaxException) {
                return false
            }
        return when (uri.scheme?.lowercase()) {
            "data", "blob", "about" -> true
            "https" -> uri.host?.lowercase() in fontHosts
            else -> false
        }
    }

    private fun schemeOf(url: String): String? =
        try {
            URI(url).scheme?.lowercase()
        } catch (error: URISyntaxException) {
            null
        }

    /** The script that delivers a host message to the page: an ordinary `message` event on its own window, which is what the page listens for under this host. */
    fun deliveryScript(messageJson: String): String = "window.postMessage($messageJson,'*');"
}
