/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.784496
+ Revised: 	2026/12/08 21:44:58.021953
*/

/*
 * The web view's cookie jar as the model's SessionCookies: the session
 * cookie a phone sign-in gets goes into Android's CookieManager for its
 * server, so the panel's pages open signed in. A lock (and a forget, a
 * switch, a new start) removes every cookie and everything else the pages
 * left on the phone: their web storage (localStorage, IndexedDB) and the
 * web view's HTTP cache, so nothing of one session is there for the next.
 */
package com.breren.renar.admin.platform.panel

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.session.ApiException
import com.breren.renar.admin.model.session.ApiFailure
import com.breren.renar.admin.model.session.SessionCookie
import com.breren.renar.admin.model.session.SessionCookies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** [SessionCookies] in Android's CookieManager. */
class WebViewSessionCookies(
    private val context: Context,
    private val log: Logger,
) : SessionCookies {
    private val manager: CookieManager
        get() = CookieManager.getInstance()

    // The HTTP cache is the app's, not a web view's: one hidden view, made on the first clear (on the main
    // thread) and kept, clears it each time instead of a new web engine instance per lock.
    private val cacheCleaner: WebView by lazy { WebView(context) }

    override suspend fun install(
        server: PairedServer,
        cookie: SessionCookie,
    ) = withContext(Dispatchers.Main) {
        val accepted =
            suspendCancellableCoroutine { continuation ->
                manager.setCookie(server.address.home, cookie.setCookieHeader) { continuation.resume(it) }
            }
        flush()
        if (!accepted) {
            // Going on would open the login page, which signs in again: a loop. Stop with a problem instead.
            log.error("cookie_refused", null, "server" to server.address.origin)
            throw ApiException(ApiFailure.CookieRefused)
        }
    }

    override suspend fun clear() =
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                manager.removeAllCookies { continuation.resume(Unit) }
            }
            WebStorage.getInstance().deleteAllData()
            cacheCleaner.clearCache(true)
            flush()
            log.info("session_data_cleared")
        }

    /** Writes the cookie store to disk off the main thread: flush() is blocking file I/O. */
    private suspend fun flush() = withContext(Dispatchers.IO) { manager.flush() }
}
