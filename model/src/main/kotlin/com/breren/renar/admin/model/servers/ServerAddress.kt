/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.943764
+ Revised: 	2026/12/14 19:39:11.099274
*/

/*
 * Where a paired panel lives: scheme, host, port and the panel's secret path
 * (ADMIN_PATH). Parsing refuses anything that isn't a plain http(s) URL with
 * a path; whether http is allowed at all is the pairing invite's rule
 * (pairing/PairingInvite.kt).
 */
package com.breren.renar.admin.model.servers

import kotlinx.serialization.Serializable
import java.net.URI
import java.net.URISyntaxException

/** A panel's address: `scheme://host[:port]` plus the admin path, which every panel URL starts with. */
@Serializable
data class ServerAddress(
    val scheme: String,
    val host: String,
    val port: Int,
    val adminPath: String,
) {
    /** The Host header a request to this server carries: the host, plus `:port` when it isn't the scheme's default. */
    val hostHeader: String
        get() = if (port == defaultPort(scheme)) host else "$host:$port"

    /** `scheme://host[:port]`. */
    val origin: String
        get() = "$scheme://$hostHeader"

    /** The panel's base URL, as the QR code gives it (`origin` + admin path, no trailing slash). */
    val base: String
        get() = origin + adminPath

    /** The panel's home page. */
    val home: String
        get() = "$base/"

    val isHttps: Boolean
        get() = scheme == HTTPS

    /** An absolute URL for a path under the admin path (`/devices/pair`). */
    fun endpoint(path: String): String = base + path

    companion object {
        const val HTTPS = "https"
        const val HTTP = "http"
        private const val HTTPS_PORT = 443
        private const val HTTP_PORT = 80
        private val PORTS = 1..65_535

        fun defaultPort(scheme: String): Int = if (scheme == HTTPS) HTTPS_PORT else HTTP_PORT

        /**
         * The address in [text] (`https://host[:port]/admin-path`), or null when it
         * isn't an absolute http(s) URL with a host, a port from 1 to 65535 and a
         * non-root path and nothing else (no user info, query or fragment). The host
         * is kept in one spelling, lower case without the DNS root's trailing dot,
         * so one server can't be paired twice under two spellings.
         */
        fun parse(text: String): ServerAddress? {
            val uri = uriOf(text)?.takeIf(::hasNothingElse) ?: return null
            val scheme = uri.scheme?.lowercase()?.takeIf { it == HTTPS || it == HTTP } ?: return null
            val host = hostOf(uri) ?: return null
            val port = if (uri.port == -1) defaultPort(scheme) else uri.port
            val path = uri.rawPath.orEmpty().trimEnd('/')
            return if (port in PORTS && path.startsWith("/")) ServerAddress(scheme, host, port, path) else null
        }

        /** The host in its one spelling: lower case, without the DNS root's trailing dot; null when there is none. */
        private fun hostOf(uri: URI): String? {
            val host = uri.host ?: return null
            return host.lowercase().removeSuffix(".").ifEmpty { null }
        }

        /** No user info, query or fragment: nothing a panel address ever has. */
        private fun hasNothingElse(uri: URI): Boolean =
            uri.rawUserInfo == null && uri.rawQuery == null && uri.rawFragment == null

        private fun uriOf(text: String): URI? =
            try {
                URI(text.trim())
            } catch (_: URISyntaxException) {
                null
            }
    }
}
