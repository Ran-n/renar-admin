/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.753010
+ Revised: 	2026/12/08 19:25:09.768329
*/

/*
 * The panel's web view rules (LinkPolicy in the model decides): pages of
 * the paired panel open inside, its login page means the session ended (the
 * app signs in again with the key and comes back), any other link opens in
 * the browser, `javascript:`/`file:`/`intent:` and the like open nowhere. A
 * certificate error is never skipped. Main-frame load failures become the
 * model's problems (no network, server down, certificate). Events go to the
 * app through PanelEvents (dispatched to AccessController by
 * app/PanelBridge.kt).
 */
package com.breren.renar.admin.platform.panel

import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.panel.LinkPolicy
import com.breren.renar.admin.model.panel.LinkTarget
import com.breren.renar.admin.platform.network.NetworkStatus

/** What the panel's web view tells the app. */
interface PanelEvents {
    /** A panel page finished loading. */
    fun pageShown(url: String)

    /** The panel sent the person to its login page; [returnUrl] is the page they were going to. */
    fun sessionEnded(returnUrl: String?)

    /** A link to somewhere else: open it in the browser. */
    fun openOutside(url: String)

    /** The page couldn't load. */
    fun pageProblem(problem: Problem)

    /** The web view's renderer died; the view can't be used again and must be replaced. */
    fun rendererGone()
}

/** Applies the panel's rules to one web view. */
class PanelWebViewClient(
    private val policy: LinkPolicy,
    private val events: PanelEvents,
    private val network: NetworkStatus,
    private val log: Logger,
) : WebViewClient() {
    private var lastInsideUrl: String? = null

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        if (!request.isForMainFrame) return false
        val url = request.url.toString()
        return when (policy.target(url)) {
            LinkTarget.INSIDE -> openInside(view, request)
            LinkTarget.LOGIN -> endSession(view)
            LinkTarget.OUTSIDE -> true.also { events.openOutside(url) }
            LinkTarget.BLOCKED -> true.also { log.warn("link_blocked", "scheme" to request.url.scheme) }
        }
    }

    override fun onPageStarted(
        view: WebView,
        url: String,
        favicon: Bitmap?,
    ) {
        when (policy.target(url)) {
            // The page being opened, so an expired session returns to it (also for loads the app starts).
            LinkTarget.INSIDE -> lastInsideUrl = url
            LinkTarget.LOGIN -> endSession(view)
            // Loads shouldOverrideUrlLoading never sees (a form POST, a load the app starts) get the same rules.
            LinkTarget.OUTSIDE -> {
                view.stopLoading()
                events.openOutside(url)
            }
            LinkTarget.BLOCKED -> {
                view.stopLoading()
                log.warn("link_blocked", "scheme" to url.substringBefore(':', "").take(MAX_SCHEME))
            }
        }
    }

    override fun onPageFinished(
        view: WebView,
        url: String,
    ) {
        if (policy.target(url) == LinkTarget.INSIDE) {
            lastInsideUrl = url
            events.pageShown(url)
        }
    }

    override fun onReceivedSslError(
        view: WebView,
        handler: SslErrorHandler,
        error: SslError,
    ) {
        handler.cancel()
        log.warn("certificate_refused", "primary_error" to error.primaryError)
        events.pageProblem(Problem.CERTIFICATE)
    }

    override fun onReceivedError(
        view: WebView,
        request: WebResourceRequest,
        error: WebResourceError,
    ) {
        if (!request.isForMainFrame) return
        val problem = WebErrors.problemOf(error.errorCode, network)
        log.warn("page_failed", "code" to error.errorCode, "problem" to problem)
        events.pageProblem(problem)
    }

    override fun onReceivedHttpError(
        view: WebView,
        request: WebResourceRequest,
        errorResponse: WebResourceResponse,
    ) {
        if (!request.isForMainFrame || errorResponse.statusCode < SERVER_ERROR) return
        log.warn("page_server_error", "status" to errorResponse.statusCode)
        events.pageProblem(Problem.SERVER_DOWN)
    }

    // Without this the system kills the whole app with the renderer (the default answer is false).
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        log.error("renderer_gone", null, "crashed" to detail.didCrash())
        events.rendererGone()
        return true
    }

    /**
     * Lets the web view load the page, adding the Cloudflare headers itself when the page needs them.
     * loadUrl(url, headers) is the only way a web view sends extra headers on a navigation, so a link
     * that needs them is cancelled here and started again with them. Redirects are left to the web
     * view: loading one again would repeat it.
     */
    private fun openInside(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        val url = request.url.toString()
        lastInsideUrl = url
        val headers = policy.cloudflareHeadersFor(url)
        if (headers.isEmpty() || request.isRedirect) return false
        view.loadUrl(url, headers)
        return true
    }

    private fun endSession(view: WebView): Boolean {
        view.stopLoading()
        log.info("login_page_intercepted")
        events.sessionEnded(lastInsideUrl)
        return true
    }

    private companion object {
        const val SERVER_ERROR = 500
        const val MAX_SCHEME = 16
    }
}

/** The web view's error codes as the model's problems. */
object WebErrors {
    fun problemOf(
        errorCode: Int,
        network: NetworkStatus,
    ): Problem =
        when {
            errorCode == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> Problem.CERTIFICATE
            network.isOnline() -> Problem.SERVER_DOWN
            else -> Problem.NO_NETWORK
        }
}
