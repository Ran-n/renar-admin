/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.822890
+ Revised: 	2026/12/14 20:03:52.772557
*/

/*
 * The pairing invite a QR code on the panel's Phones page holds:
 * `{"v":1,"server":"https://host/admin-path","code":"…"}`, optionally with a
 * Cloudflare Access service token (`cf_client_id`, `cf_client_secret`).
 * The backend writes it in renar-backend's routers/admin/devices.py
 * (qr_payload). Scanning is :platform's (QrScanner); pairing itself is
 * session/SignIn.kt.
 */
package com.breren.renar.admin.model.pairing

import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.servers.CloudflareToken
import com.breren.renar.admin.model.servers.ServerAddress
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/** A valid invite: the server, the one-use pairing code and the Cloudflare token, if any. */
data class PairingInvite(
    val server: ServerAddress,
    val code: String,
    val cloudflare: CloudflareToken?,
) {
    override fun toString(): String = "PairingInvite(server=${server.base}, code=<hidden>, cloudflare=$cloudflare)"
}

/** Whether plain http servers may be paired: only debug builds allow it, for the dev backend on a computer. */
enum class TransportPolicy { HTTPS_ONLY, HTTP_ALLOWED }

/** What reading a scanned code gave: an invite, or the problem with it. */
sealed interface InviteReading {
    data class Valid(
        val invite: PairingInvite,
    ) : InviteReading

    data class Invalid(
        val problem: Problem,
    ) : InviteReading
}

/** Reads scanned QR text into a [PairingInvite]. */
class PairingInviteReader(
    private val transport: TransportPolicy,
) {
    /** The invite in [text], or why it can't be one (never throws). */
    fun read(text: String): InviteReading {
        val json = parseObject(text) ?: return InviteReading.Invalid(Problem.NOT_AN_INVITE)
        val version = (json[VERSION] as? JsonPrimitive)?.takeUnless { it.isString }?.intOrNull
        return when {
            version == null || version < SUPPORTED_VERSION -> InviteReading.Invalid(Problem.NOT_AN_INVITE)
            version > SUPPORTED_VERSION -> InviteReading.Invalid(Problem.NEWER_INVITE)
            else -> readVersion1(json)
        }
    }

    private fun readVersion1(json: JsonObject): InviteReading {
        val server = json.text(SERVER)?.let(ServerAddress::parse)
        val code = json.text(CODE)?.takeIf { it.isNotBlank() && it.length <= MAX_CODE_LENGTH }
        val cloudflare = readCloudflare(json)
        return when {
            server == null || code == null || cloudflare == null -> InviteReading.Invalid(Problem.NOT_AN_INVITE)
            !server.isHttps && transport == TransportPolicy.HTTPS_ONLY -> InviteReading.Invalid(Problem.NOT_HTTPS)
            else -> InviteReading.Valid(PairingInvite(server, code, cloudflare.token))
        }
    }

    /**
     * The token, absent (both fields missing), or null when only one field is there or either isn't a
     * header value: printable ASCII without spaces, at most [MAX_CLOUDFLARE_LENGTH] characters. Any other
     * character would be refused only when the request is built, by an error whose message quotes it.
     */
    private fun readCloudflare(json: JsonObject): CloudflareReading? {
        val id = json.text(CF_CLIENT_ID)
        val secret = json.text(CF_CLIENT_SECRET)
        return when {
            CF_CLIENT_ID !in json && CF_CLIENT_SECRET !in json -> CloudflareReading(null)
            id == null || secret == null || !isHeaderValue(id) || !isHeaderValue(secret) -> null
            else -> CloudflareReading(CloudflareToken(id, secret))
        }
    }

    private fun isHeaderValue(text: String): Boolean =
        text.length in 1..MAX_CLOUDFLARE_LENGTH && text.all { it in HEADER_CHARACTERS }

    private class CloudflareReading(
        val token: CloudflareToken?,
    )

    private fun parseObject(text: String): JsonObject? =
        try {
            Json.parseToJsonElement(text.trim()) as? JsonObject
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

    companion object {
        const val SUPPORTED_VERSION = 1
        const val MAX_CODE_LENGTH = 64
        const val MAX_CLOUDFLARE_LENGTH = 512
        private val HEADER_CHARACTERS = '!'..'~'
        private const val VERSION = "v"
        private const val SERVER = "server"
        private const val CODE = "code"
        private const val CF_CLIENT_ID = "cf_client_id"
        private const val CF_CLIENT_SECRET = "cf_client_secret"
    }
}
