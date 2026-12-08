/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.784496
+ Revised: 	2026/12/08 17:46:09.206790
*/

/*
 * The web view's cookie jar as the model's SessionCookies: the session
 * cookie a phone sign-in gets goes into Android's CookieManager for its
 * server, so the panel's pages open signed in; a lock removes every
 * cookie.
 */
package com.breren.renar.admin.platform.panel

import android.webkit.CookieManager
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
    private val log: Logger,
) : SessionCookies {
    private val manager: CookieManager
        get() = CookieManager.getInstance()

    override suspend fun install(
        server: PairedServer,
        cookie: SessionCookie,
    ) = withContext(Dispatchers.Main) {
        val accepted =
            suspendCancellableCoroutine { continuation ->
                manager.setCookie(server.address.home, cookie.setCookieHeader) { continuation.resume(it) }
            }
        manager.flush()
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
            manager.flush()
            log.info("cookies_cleared")
        }
}
