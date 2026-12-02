/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.685493
+ Revised: 	2026/12/01 11:18:08.685493
*/

/*
 * Files the panel offers for download go to Android's download manager,
 * which shows them in the notification shade and the Downloads app. The
 * request carries the panel's session cookie and the Cloudflare Access
 * headers only when the file is on the paired server. Android 10 and up
 * save to the shared Downloads folder (no permission needed); Android 9
 * saves to the app's own Downloads folder, which needs no permission either.
 */
package com.breren.renar.admin.platform.panel

import android.app.DownloadManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import androidx.core.net.toUri
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.panel.LinkPolicy

/** One download the web view asked for. */
class PanelDownload(
    val url: String,
    val userAgent: String,
    val contentDisposition: String?,
    val mimeType: String?,
)

/** Starts downloads with the system's download manager. */
class PanelDownloads(
    private val context: Context,
    private val log: Logger,
) {
    /** Queues [download]; schemes other than http(s) (blob:, data:) are refused and logged. */
    fun start(
        download: PanelDownload,
        policy: LinkPolicy,
    ) {
        val uri = download.url.toUri()
        if (uri.scheme != "https" && uri.scheme != "http") {
            log.warn("download_refused", "scheme" to uri.scheme)
            return
        }
        val name = URLUtil.guessFileName(download.url, download.contentDisposition, download.mimeType)
        val request =
            DownloadManager
                .Request(uri)
                .setMimeType(download.mimeType)
                .addRequestHeader("User-Agent", download.userAgent)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setTitle(name)
        if (policy.isSameOrigin(download.url)) {
            CookieManager.getInstance().getCookie(download.url)?.let { request.addRequestHeader("Cookie", it) }
        }
        policy.cloudflareHeadersFor(download.url).forEach { (header, value) -> request.addRequestHeader(header, value) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
        } else {
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
        }
        context.getSystemService(DownloadManager::class.java)?.enqueue(request)
            ?: log.error("download_manager_missing", null)
        log.info("download_queued", "mime" to download.mimeType)
    }
}
