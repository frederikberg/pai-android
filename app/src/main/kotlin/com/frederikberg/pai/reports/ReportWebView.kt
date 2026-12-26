package com.frederikberg.pai.reports

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.reports.ReportSandbox
import com.frederikberg.pai.kit.reports.ReportViewerStore
import java.io.ByteArrayInputStream

/**
 * One report's page in a web view that gives its scripts none of the app's powers
 * ([ReportSandbox] says how and why). The page arrives as a string, fetched with the token and loaded with
 * no base URL, so its origin is opaque and the token is nowhere a script can reach. The page posts to the
 * one bridge; the store answers, and the answer is posted back into the page. Every change of an item's
 * state, whoever caused it (a tap here, an answer from another device, a send), reaches the page through
 * [itemsMessage].
 *
 * Android ends the process that draws web pages when memory is short. Left unhandled that closes the app, so
 * the page is loaded again into a new web view; one that keeps dying waits for a tap.
 */
@Composable
fun ReportWebView(
    store: ReportViewerStore,
    html: String,
    itemsMessage: String,
    onOpenLink: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val background = MaterialTheme.colorScheme.background.toArgb()
    var deaths by remember(store, html) { mutableIntStateOf(0) }
    if (deaths > AUTOMATIC_RELOADS) {
        Box(modifier.clickable { deaths = 0 }, contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.reports_page_gone),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp).testTag(ReportWebTags.GONE),
            )
        }
        return
    }
    val host = remember(store, html, deaths) { ReportWebHost(context, store, background, html) }
    host.onOpenLink = onOpenLink
    host.onGone = { deaths++ }
    var ready by remember(host) { mutableStateOf(false) }
    host.onReady = { ready = true }
    LaunchedEffect(host, itemsMessage) { host.deliverItems(itemsMessage) }
    DisposableEffect(host) { onDispose { host.destroy() } }
    Box(modifier) {
        key(host) { AndroidView(factory = { host.webView }, modifier = Modifier.fillMaxSize()) }
        // A web view draws nothing until its page has loaded; a fixed line says it is on its way. No
        // spinner: an endlessly repeating animation costs battery for as long as the page takes.
        if (!ready) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.reports_loading_report),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(ReportWebTags.LOADING),
                )
            }
        }
    }
}

object ReportWebTags {
    const val LOADING = "report-web-loading"
    const val GONE = "report-web-gone"
}

/** How often a page whose process died is loaded again before the person is asked. */
private const val AUTOMATIC_RELOADS = 2

/** The web view of one report and the bridge the page posts through. */
@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
internal class ReportWebHost(
    context: Context,
    private val store: ReportViewerStore,
    background: Int,
    html: String,
) {
    var onOpenLink: (String) -> Unit = {}

    /** Called when the process drawing the page died: this web view is of no further use. */
    var onGone: () -> Unit = {}

    /** Called once the loaded page can be drawn. */
    var onReady: () -> Unit = {}
    private val main = Handler(Looper.getMainLooper())
    private var delivered: String? = null
    private var destroyed = false
    private val deliverer: (String) -> Unit = { json -> main.post { deliverNow(json) } }

    val webView: WebView =
        WebView(context).apply {
            layoutParams =
                ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundColor(background)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = false
                allowFileAccess = false
                allowContentAccess = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                setGeolocationEnabled(false)
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(true)
                mediaPlaybackRequiresUserGesture = true
                // Pinch zoom, whatever the page's viewport says, which is what a figure needs.
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                useWideViewPort = true
            }
            addJavascriptInterface(Bridge(), ReportSandbox.BRIDGE)
            webViewClient = PageClient()
            webChromeClient = LinkWindows()
        }

    init {
        store.deliver = deliverer
        webView.loadDataWithBaseURL(null, ReportSandbox.harden(html), "text/html", "utf-8", null)
    }

    /** Posts the items to the page when they are not what it was last sent. */
    fun deliverItems(message: String) {
        if (destroyed || message == delivered) return
        delivered = message
        deliverNow(message)
    }

    private fun deliverNow(json: String) {
        if (!destroyed) webView.evaluateJavascript(ReportSandbox.deliveryScript(json), null)
    }

    fun destroy() {
        destroyed = true
        if (store.deliver === deliverer) store.deliver = null
        webView.removeJavascriptInterface(ReportSandbox.BRIDGE)
        webView.stopLoading()
        webView.destroy()
    }

    /** The page's way to the app; its calls arrive on a web view thread. */
    private inner class Bridge {
        @JavascriptInterface
        fun post(json: String) {
            main.post { if (!destroyed) store.receive(json)?.let(::deliverNow) }
        }
    }

    private inner class PageClient : WebViewClient() {
        override fun onPageFinished(
            view: WebView,
            url: String?,
        ) {
            // A loaded page is not yet a drawn one: until this comes the web view is still white.
            view.postVisualStateCallback(
                0,
                object : WebView.VisualStateCallback() {
                    override fun onComplete(requestId: Long) {
                        main.post { if (!destroyed) onReady() }
                    }
                },
            )
        }

        override fun onRenderProcessGone(
            view: WebView,
            detail: RenderProcessGoneDetail,
        ): Boolean {
            main.post { if (!destroyed) onGone() }
            return true
        }

        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean = navigate(request.url.toString(), request.hasGesture())

        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? =
            if (ReportSandbox.allowsRequest(request.url.toString())) {
                null
            } else {
                WebResourceResponse(
                    "text/plain",
                    "utf-8",
                    403,
                    "Blocked",
                    emptyMap(),
                    ByteArrayInputStream(ByteArray(0)),
                )
            }
    }

    /** True when the web view must not take the navigation itself. */
    private fun navigate(
        url: String,
        tapped: Boolean,
    ): Boolean =
        when (val decision = ReportSandbox.decide(url, tapped)) {
            ReportSandbox.Navigation.Allow -> false
            is ReportSandbox.Navigation.ConfirmOpening -> {
                main.post { onOpenLink(decision.url) }
                true
            }
            ReportSandbox.Navigation.Cancel -> true
        }

    /** `target="_blank"` and `window.open`: never a second web view of the page, only the confirmed link. */
    private inner class LinkWindows : WebChromeClient() {
        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            val catcher = WebView(view.context)
            catcher.webViewClient =
                object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        navigate(request.url.toString(), isUserGesture)
                        main.post { view.destroy() }
                        return true
                    }

                    // Every web view of the app answers for the shared process, the link catcher too.
                    override fun onRenderProcessGone(
                        view: WebView,
                        detail: RenderProcessGoneDetail,
                    ): Boolean {
                        main.post { view.destroy() }
                        return true
                    }
                }
            (resultMsg.obj as WebView.WebViewTransport).webView = catcher
            resultMsg.sendToTarget()
            return true
        }
    }
}
