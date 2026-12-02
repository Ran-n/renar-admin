/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.943764
+ Revised: 	2026/12/01 11:18:06.943764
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

        fun defaultPort(scheme: String): Int = if (scheme == HTTPS) HTTPS_PORT else HTTP_PORT

        /**
         * The address in [text] (`https://host[:port]/admin-path`), or null when it
         * isn't an absolute http(s) URL with a host and a non-root path and nothing else
         * (no user info, query or fragment).
         */
        fun parse(text: String): ServerAddress? {
            val uri = uriOf(text) ?: return null
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            val path = uri.rawPath.orEmpty().trimEnd('/')
            val usable =
                (scheme == HTTPS || scheme == HTTP) &&
                    !host.isNullOrEmpty() &&
                    path.startsWith("/") &&
                    uri.rawUserInfo == null &&
                    uri.rawQuery == null &&
                    uri.rawFragment == null
            val port = if (uri.port == -1) defaultPort(scheme.orEmpty()) else uri.port
            return if (usable) ServerAddress(scheme.orEmpty(), host.orEmpty(), port, path) else null
        }

        private fun uriOf(text: String): URI? =
            try {
                URI(text.trim())
            } catch (_: URISyntaxException) {
                null
            }
    }
}
