/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.561399
+ Revised: 	2026/12/08 21:20:48.081850
*/

/*
 * Connects the panel's web view to the model: navigations and load problems
 * from PanelWebViewClient go to AccessController, links to elsewhere go to
 * the browser. Also hosts the web view in Compose (PanelView): one web view
 * per open server, (re)loading whenever the model's page visit changes.
 */
package com.breren.renar.admin.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import com.breren.renar.admin.model.access.AccessController
import com.breren.renar.admin.model.access.AccessState
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.panel.LinkPolicy
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.platform.panel.PanelEvents
import com.breren.renar.admin.platform.panel.PanelHost
import com.breren.renar.admin.ui.R

/** The web view's events, dispatched to the model and the system. */
class PanelBridge(
    private val activity: MainActivity,
    private val access: AccessController,
    private val log: Logger,
    private val renewWebView: () -> Unit = {},
) : PanelEvents {
    override fun pageShown(url: String) = access.pageShown(url)

    override fun sessionEnded(returnUrl: String?) = access.sessionEnded(returnUrl)

    override fun pageProblem(problem: Problem) = access.pageProblem(problem)

    /** A new web view replaces the dead one, behind the problem screen; Retry loads the page in it. */
    override fun rendererGone() {
        renewWebView()
        access.pageProblem(Problem.APP_FAILURE)
    }

    override fun openOutside(url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (error: ActivityNotFoundException) {
            // the error's message holds the whole address (the admin path included): never logged
            log.warn("no_app_for_link", "scheme" to url.toUri().scheme, "error" to error::class.simpleName)
            Toast.makeText(activity, R.string.link_no_app, Toast.LENGTH_LONG).show()
        }
    }
}

/** The open server's web view, loading [open]'s page on each new visit. */
@Composable
fun PanelView(
    modifier: Modifier,
    server: PairedServer,
    open: AccessState.Open,
    holder: WebViewHolder,
) {
    val container = (LocalContext.current.applicationContext as AdminApplication).container
    val webView =
        remember(
            server.id,
            holder.generation,
        ) { container.panels.create(holder.context, server, holder.host).also { holder.current = it } }
    LaunchedEffect(webView, open.visit) {
        webView.loadUrl(open.url, LinkPolicy(server).cloudflareHeadersFor(open.url))
    }
    DisposableEffect(webView) {
        onDispose {
            if (holder.current === webView) holder.current = null
            webView.stopLoading()
            webView.destroy()
        }
    }
    // Keyed: AndroidView builds its view once, and a renewed web view must take the old one's place.
    key(webView) { AndroidView(factory = { webView }, modifier = modifier) }
}

/** What the web views are made with, and the one on screen (so Back can go to the previous page). */
class WebViewHolder(
    val context: MainActivity,
    val host: PanelHost,
) {
    var current: WebView? = null

    /** Changes when the web view must be built again (its renderer died). */
    var generation by mutableIntStateOf(0)
        private set

    fun renew() {
        generation++
    }
}
