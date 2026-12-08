/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.664091
+ Revised: 	2026/12/08 21:32:04.619764
*/

/*
 * Every problem the person using the app can meet, by name. :ui turns each
 * into its sentence in every language (ui/.../shared/Texts.kt); the model
 * only decides which one applies and what the screen offers next.
 */
package com.breren.renar.admin.model.access

/** A problem shown to the person, with what the screen offers to do about it. */
enum class Problem(
    val remedy: Remedy,
) {
    /** The phone has no network connection. */
    NO_NETWORK(Remedy.RETRY),

    /** The server can't be reached or answered with a server error. */
    SERVER_DOWN(Remedy.RETRY),

    /** The server's certificate wasn't trusted; never skippable. */
    CERTIFICATE(Remedy.RETRY),

    /** The server refused this phone's signature: it was removed (or its account can't sign in). */
    PHONE_REMOVED(Remedy.PAIR_AGAIN),

    /** The phone's key is gone or was invalidated by a new fingerprint (Android's rule). */
    KEY_INVALIDATED(Remedy.PAIR_AGAIN),

    /** The pairing code was refused: expired, used, or the account has the most phones. */
    PAIRING_REFUSED(Remedy.SCAN_AGAIN),

    /** The scanned code isn't a renar admin pairing code. */
    NOT_AN_INVITE(Remedy.SCAN_AGAIN),

    /** The pairing code is from a newer panel; this app needs an update. */
    NEWER_INVITE(Remedy.SCAN_AGAIN),

    /** The pairing code points at a server without HTTPS. */
    NOT_HTTPS(Remedy.SCAN_AGAIN),

    /** The phone has no screen lock, so no key can be protected. */
    NO_SCREEN_LOCK(Remedy.RETRY),

    /** The fingerprint or face sensor is busy or unavailable for now. */
    SENSOR_UNAVAILABLE(Remedy.RETRY),

    /** Too many failed attempts; the phone's lock must be used first. */
    LOCKED_OUT(Remedy.RETRY),

    /** The person closed the fingerprint prompt. */
    CANCELLED(Remedy.RETRY),

    /** Something in the app went wrong (logged as an error). */
    APP_FAILURE(Remedy.RETRY),
}

/** What a problem's screen offers. */
enum class Remedy {
    /** Try the same thing again. */
    RETRY,

    /** Scan a new pairing code. */
    SCAN_AGAIN,

    /** Forget this server's pairing and scan a new code. */
    PAIR_AGAIN,
}
