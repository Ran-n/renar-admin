/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.854156
+ Revised: 	2026/12/08 19:25:09.706324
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
        val path = pathOf(uri)
        return when {
            scheme !in OPENABLE_SCHEMES -> LinkTarget.BLOCKED
            !isSameServer(uri) -> LinkTarget.OUTSIDE
            path == null || !isUnderAdminPath(path) -> LinkTarget.OUTSIDE
            isLoginPage(path) -> LinkTarget.LOGIN
            else -> LinkTarget.INSIDE
        }
    }

    /**
     * The path as the web view will request it: `.` and `..` segments resolved, so
     * `/admin/../other` is `/other`. Null when it still climbs above the root or hides a dot
     * segment as `%2e`, which no panel page needs.
     */
    private fun pathOf(uri: URI): String? {
        val path = uri.normalize().rawPath.orEmpty()
        val hidesDots = path.contains(ENCODED_DOT, ignoreCase = true)
        return path.takeUnless { hidesDots || it.startsWith("/..") }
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
        private const val ENCODED_DOT = "%2e"
    }
}
