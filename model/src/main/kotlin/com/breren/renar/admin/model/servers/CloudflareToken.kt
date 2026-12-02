/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.884375
+ Revised: 	2026/12/01 11:18:06.884375
*/

/*
 * The Cloudflare Access service token a QR code may carry. It only opens
 * Cloudflare's door in front of the panel; the phone's own key is still
 * needed. Sent only to its own server's host (panel/LinkPolicy.kt).
 */
package com.breren.renar.admin.model.servers

import kotlinx.serialization.Serializable

/** A Cloudflare Access service token. [toString] never shows the secret. */
@Serializable
data class CloudflareToken(
    val clientId: String,
    val clientSecret: String,
) {
    /** The two request headers Cloudflare Access reads. */
    fun headers(): Map<String, String> = mapOf(CLIENT_ID_HEADER to clientId, CLIENT_SECRET_HEADER to clientSecret)

    override fun toString(): String = "CloudflareToken(clientId=$clientId, clientSecret=<hidden>)"

    companion object {
        const val CLIENT_ID_HEADER = "CF-Access-Client-Id"
        const val CLIENT_SECRET_HEADER = "CF-Access-Client-Secret"
    }
}
