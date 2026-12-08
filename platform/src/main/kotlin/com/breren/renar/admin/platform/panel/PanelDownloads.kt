/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.685493
+ Revised: 	2026/12/08 19:54:30.089662
*/

/*
 * Files the panel offers for download go to Android's download manager,
 * which shows them in the notification shade and the Downloads app. The
 * request carries the panel's session cookie and the Cloudflare Access
 * headers only when the file is on the paired server. Android 10 and up
 * save to the shared Downloads folder (no permission needed); Android 9
 * saves to the app's own Downloads folder, which needs no permission either.
 * The download manager fetches over plain HTTP whatever the app's network
 * security config says, so the app's transport rule is applied here: a
 * release build downloads over HTTPS only. A refused download is logged by
 * its scheme alone and told to the person in a short message.
 */
package com.breren.renar.admin.platform.panel

import android.app.DownloadManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.net.toUri
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.pairing.TransportPolicy
import com.breren.renar.admin.model.panel.LinkPolicy
import com.breren.renar.admin.platform.R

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
    private val transport: TransportPolicy,
    private val log: Logger,
) {
    /** Queues [download], or refuses it (see [DownloadRules]) with a log line and a message. */
    fun start(
        download: PanelDownload,
        policy: LinkPolicy,
    ) {
        val verdict = DownloadRules.verdictFor(download.url, transport)
        if (verdict != DownloadVerdict.ALLOWED) return refuse(download.url, verdict)
        val uri = download.url.toUri()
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

    private fun refuse(
        url: String,
        verdict: DownloadVerdict,
    ) {
        log.warn("download_refused", "scheme" to DownloadRules.schemeOf(url), "verdict" to verdict)
        @StringRes val message =
            if (verdict == DownloadVerdict.NOT_HTTPS) R.string.download_not_https else R.string.download_unsupported
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}

/** Whether a download may go to the download manager. */
enum class DownloadVerdict {
    ALLOWED,

    /** Plain `http:` where only HTTPS is allowed. */
    NOT_HTTPS,

    /** Anything that isn't a web address the download manager can fetch (`blob:`, `data:`, …). */
    UNSUPPORTED,
}

/** The download rules, apart so they can be tested without Android. */
object DownloadRules {
    private const val MAX_SCHEME = 16

    fun verdictFor(
        url: String,
        transport: TransportPolicy,
    ): DownloadVerdict =
        when (schemeOf(url)) {
            "https" -> DownloadVerdict.ALLOWED
            "http" ->
                if (transport ==
                    TransportPolicy.HTTP_ALLOWED
                ) {
                    DownloadVerdict.ALLOWED
                } else {
                    DownloadVerdict.NOT_HTTPS
                }
            else -> DownloadVerdict.UNSUPPORTED
        }

    /** The scheme alone, lower case and short: the only part of a refused address that is logged. */
    fun schemeOf(url: String): String =
        url
            .trim()
            .substringBefore(':', "")
            .lowercase()
            .take(MAX_SCHEME)
}
