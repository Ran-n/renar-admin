/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 21:02:48.004119
+ Revised: 	2026/12/08 21:02:48.004119
*/

/*
 * When automatic update checks run: the first a minute after the app
 * opens (so it doesn't compete with start-up), then the controller's
 * rule decides each hour whether one is due (24 hours after the last
 * successful check, 1 hour after a failed one), for as long as the app
 * is open. Quitting stops it; opening again starts it anew. Checks while
 * a window is open in the background are fine: they only read.
 */
package com.breren.renar.admin.model.update

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Duration

/** Runs [UpdateController.checkIfDue] on the updater rule's schedule in [scope]. */
class UpdateSchedule(
    private val update: UpdateController,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    /** The app opened: starts the schedule unless it already runs. */
    fun start() {
        if (job?.isActive == true) return
        job =
            scope.launch {
                delay(FIRST_CHECK.toMillis())
                while (isActive) {
                    update.checkIfDue()
                    delay(POLL.toMillis())
                }
            }
    }

    /** The app quit: no more automatic checks until it opens again. */
    fun stop() {
        job?.cancel()
        job = null
    }

    companion object {
        /** The first automatic check after opening. */
        val FIRST_CHECK: Duration = Duration.ofSeconds(60)

        /** How often the schedule asks whether a check is due. */
        val POLL: Duration = Duration.ofHours(1)
    }
}
