/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.720347
+ Revised: 	2026/12/08 19:37:33.660547
*/

/*
 * Makes the panel's web view: JavaScript on (the panel uses it); file and
 * content access, mixed content, multiple windows and remote debugging off;
 * no JavaScript bridge. File upload goes to the app's picker (FileChooser)
 * and downloads to the system's download manager (PanelDownloads), each
 * carrying the session cookie and Cloudflare headers only for the paired
 * server. The navigation rules are PanelWebViewClient's.
 */
package com.breren.renar.admin.platform.panel

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.panel.LinkPolicy
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.platform.network.NetworkStatus

/** Opens the system file picker for an upload field; the app owns the activity result. */
fun interface FileChooser {
    /** Shows the picker for [request]; [onChosen] gets the files, or null when the person cancels. */
    fun choose(
        request: FileRequest,
        onChosen: (Array<Uri>?) -> Unit,
    )
}

/** What a panel web view needs from the app. */
class PanelHost(
    val events: PanelEvents,
    val fileChooser: FileChooser,
    val network: NetworkStatus,
    val userAgentSuffix: String,
)

/** Builds web views for a paired server. */
class PanelWebViewFactory(
    private val downloads: PanelDownloads,
    private val log: Logger,
) {
    /** A web view showing [server]'s panel under its rules. */
    @SuppressLint("SetJavaScriptEnabled") // the panel's pages need JavaScript; no bridge is added
    fun create(
        context: Context,
        server: PairedServer,
        host: PanelHost,
    ): WebView {
        val policy = LinkPolicy(server)
        return WebView(context).apply {
            configure(settings, host.userAgentSuffix)
            webViewClient = PanelWebViewClient(policy, host.events, host.network, log)
            webChromeClient = UploadChromeClient(host.fileChooser)
            setDownloadListener { url, userAgent, disposition, mimeType, _ ->
                downloads.start(PanelDownload(url, userAgent, disposition, mimeType), policy)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled") // the panel's pages need JavaScript; no bridge is added
    private fun configure(
        settings: WebSettings,
        userAgentSuffix: String,
    ) {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setGeolocationEnabled(false)
        settings.userAgentString = settings.userAgentString + " " + userAgentSuffix
    }
}

/** Hands `<input type=file>` to the app's picker. */
private class UploadChromeClient(
    private val chooser: FileChooser,
) : WebChromeClient() {
    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean {
        val types =
            AcceptTypes.mimeTypes(fileChooserParams.acceptTypes.orEmpty().toList()) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
            }
        val multiple = fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE
        val request = FileRequest(types, if (multiple) FileCount.MANY else FileCount.ONE)
        chooser.choose(request) { filePathCallback.onReceiveValue(it) }
        return true
    }
}
