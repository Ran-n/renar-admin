/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.177244
+ Revised: 	2026/12/01 11:18:07.177244
*/

/*
 * The current time, injected wherever a rule depends on it (the lock, the
 * update schedule, download limits) so tests set it. The app's clock is
 * monotonic (app/AdminContainer.kt), so changing the phone's date can't
 * unlock it.
 */
package com.breren.renar.admin.model.time

import java.time.Instant

/** A source of the current time. */
fun interface Clock {
    fun now(): Instant
}
