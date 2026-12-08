/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.052627
+ Revised: 	2026/12/08 17:39:49.972026
*/

/*
 * What sign-in needs from the phone, as interfaces :platform implements:
 * the hardware-backed key (DeviceKeys), the panel's phone routes (PanelApi)
 * and the web view's cookie jar (SessionCookies). Their failures are the
 * typed exceptions below, so the model decides what the person sees.
 */
package com.breren.renar.admin.model.session

import com.breren.renar.admin.model.servers.CloudflareToken
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerAddress

/** The phone's signing keys: one P-256 key per paired server, in secure hardware, used only after an unlock. */
interface DeviceKeys {
    /** Makes a new key under [alias] (replacing one there) and returns its public key as DER SubjectPublicKeyInfo. */
    suspend fun create(alias: String): ByteArray

    /** Signs [message] (ECDSA P-256 SHA-256, DER) after asking the person to unlock; throws [KeyException]. */
    suspend fun sign(
        alias: String,
        message: ByteArray,
    ): ByteArray

    /** Deletes the key under [alias]; nothing happens when there is none. */
    fun delete(alias: String)
}

/** Why the key couldn't sign. */
enum class KeyProblem {
    /** The key is gone or Android invalidated it (a new fingerprint was enrolled). */
    INVALIDATED,

    /** The person closed the prompt. */
    CANCELLED,

    /** Too many failed attempts for now. */
    LOCKED_OUT,

    /** The phone has no screen lock or fingerprint set up. */
    NO_SCREEN_LOCK,

    /** The fingerprint or face sensor is busy or unavailable for now (it passes). */
    SENSOR_UNAVAILABLE,

    /** Anything else the key store reported (logged as an error). */
    FAILED,
}

/** A key operation that failed, with why. */
class KeyException(
    val problem: KeyProblem,
    cause: Throwable? = null,
) : Exception("key operation failed: $problem", cause)

/** The phone routes of a panel ([PanelContract]); every failure is an [ApiException]. */
interface PanelApi {
    /** Pairs this phone and returns the device id the server gave it. */
    suspend fun pair(
        server: ServerAddress,
        cloudflare: CloudflareToken?,
        body: String,
    ): Int

    /** A fresh one-use challenge for [server]'s device. */
    suspend fun challenge(server: PairedServer): String

    /** Sends the signed challenge and returns the session cookie the server set. */
    suspend fun openSession(
        server: PairedServer,
        body: String,
    ): SessionCookie
}

/** The panel's session cookie, as the `Set-Cookie` header gave it. [toString] never shows it. */
class SessionCookie(
    val setCookieHeader: String,
) {
    override fun toString(): String = "SessionCookie(<hidden>)"
}

/** Why a call to the panel failed. */
sealed interface ApiFailure {
    /** `401 {"detail":"Refused"}`: the server refused this phone or code. */
    data object Refused : ApiFailure

    /** `422`: the app sent something the server can't read, a bug in this app. */
    data class AppBug(
        val status: Int,
    ) : ApiFailure

    /** Any other status, or an answer that isn't the expected JSON. */
    data class UnexpectedAnswer(
        val status: Int,
    ) : ApiFailure

    /** The web view refused the session cookie the server set (a malformed or foreign `Set-Cookie`). */
    data object CookieRefused : ApiFailure

    /** The request didn't get an answer. */
    data class Network(
        val failure: NetworkFailure,
    ) : ApiFailure
}

/** Why a request got no answer. */
enum class NetworkFailure {
    /** The phone has no network. */
    NO_NETWORK,

    /** The server couldn't be found, refused the connection or didn't answer in time. */
    UNREACHABLE,

    /** The server's certificate isn't trusted (never skipped). */
    CERTIFICATE,
}

/** A panel call that failed. */
class ApiException(
    val failure: ApiFailure,
    cause: Throwable? = null,
) : Exception("panel call failed: $failure", cause)

/** The web view's cookies for the panels. */
interface SessionCookies {
    /**
     * Puts [cookie] in the web view's jar for [server], so its pages open signed in.
     * Throws [ApiException] with [ApiFailure.CookieRefused] when the jar refuses it.
     */
    suspend fun install(
        server: PairedServer,
        cookie: SessionCookie,
    )

    /** Removes every cookie (a lock ends every session). */
    suspend fun clear()
}
