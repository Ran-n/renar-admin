/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.753267
+ Revised: 	2026/12/08 20:37:27.764271
*/

/*
 * When the app locks: after it has been in the background for more than
 * five minutes. A lock ends the panel session (the cookie is cleared) and
 * the next look at the app asks for the fingerprint again. The app tells
 * the policy when it goes to the background and comes back
 * (LockWatcher in app/AdminApplication.kt); the clock is injected so tests set the time.
 */
package com.breren.renar.admin.model.lock

import com.breren.renar.admin.model.time.Clock
import java.time.Duration
import java.time.Instant

/** Decides whether coming back to the app needs a new unlock. */
class LockPolicy(
    private val clock: Clock,
    private val timeout: Duration = DEFAULT_TIMEOUT,
) {
    private var backgroundSince: Instant? = null
    private var closedByPerson = false

    /** The app went to the background now. */
    fun wentToBackground() {
        backgroundSince = clock.now()
    }

    /**
     * The person closed the app (its window finished, the process may live on): the next open asks
     * to unlock whatever the time away, as a fresh start does.
     */
    fun closed() {
        closedByPerson = true
    }

    /** The app came back now; true when it was closed or away longer than the timeout (the caller then locks). */
    fun cameBackNeedsLock(): Boolean {
        val since = backgroundSince
        val wasClosed = closedByPerson
        backgroundSince = null
        closedByPerson = false
        return wasClosed || (since != null && Duration.between(since, clock.now()) > timeout)
    }

    companion object {
        val DEFAULT_TIMEOUT: Duration = Duration.ofMinutes(5)
    }
}
