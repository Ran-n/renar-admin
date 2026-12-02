/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.854156
+ Revised: 	2026/12/01 11:18:06.854156
*/

/*
 * Which URLs the panel's web view may open: only the paired server's admin
 * path stays inside; its login page means the session ended; anything else
 * goes to the browser. Also which requests may carry the Cloudflare Access
 * headers: only those to the paired host. Applied by :platform's
 * PanelWebViewClient.
 */
package com.breren.renar.admin.model.panel

import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerAddress
import com.breren.renar.admin.model.session.PanelContract
import java.net.URI
import java.net.URISyntaxException

/** Where a navigation should go. */
enum class LinkTarget {
    /** A page of the paired panel: open it in the app. */
    INSIDE,

    /** The panel's login page: the session ended, sign in again with the key. */
    LOGIN,

    /** Anything else: open it in the browser. */
    OUTSIDE,

    /** Not a URL anything should open (`javascript:`, `file:`, unreadable): ignore it. */
    BLOCKED,
}

/** The link rules for one paired server. */
class LinkPolicy(
    private val server: PairedServer,
) {
    private val address = server.address

    /** Where [url] belongs. */
    fun target(url: String): LinkTarget {
        val uri = parse(url) ?: return LinkTarget.BLOCKED
        val scheme = uri.scheme?.lowercase()
        return when {
            scheme !in OPENABLE_SCHEMES -> LinkTarget.BLOCKED
            !isSameServer(uri) -> LinkTarget.OUTSIDE
            !isUnderAdminPath(uri.rawPath.orEmpty()) -> LinkTarget.OUTSIDE
            isLoginPage(uri.rawPath.orEmpty()) -> LinkTarget.LOGIN
            else -> LinkTarget.INSIDE
        }
    }

    /** The Cloudflare Access headers for a request to [url]: the token's, only for the paired host; none otherwise. */
    fun cloudflareHeadersFor(url: String): Map<String, String> {
        val token = server.cloudflare ?: return emptyMap()
        val uri = parse(url) ?: return emptyMap()
        return if (isSameServer(uri)) token.headers() else emptyMap()
    }

    /** Whether [url] is on the paired server's origin (scheme, host, port): the only place the session cookie goes. */
    fun isSameOrigin(url: String): Boolean = parse(url)?.let(::isSameServer) ?: false

    private fun isSameServer(uri: URI): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        val port = if (uri.port == -1) ServerAddress.defaultPort(scheme) else uri.port
        return scheme == address.scheme && uri.host?.lowercase() == address.host && port == address.port
    }

    private fun isUnderAdminPath(path: String): Boolean =
        path == address.adminPath || path.startsWith(address.adminPath + "/")

    private fun isLoginPage(path: String): Boolean =
        path.removePrefix(address.adminPath).trimEnd('/') == PanelContract.LOGIN_PATH

    private fun parse(url: String): URI? =
        try {
            URI(url)
        } catch (_: URISyntaxException) {
            null
        }

    companion object {
        private val OPENABLE_SCHEMES = setOf("http", "https", "mailto", "tel")
    }
}
