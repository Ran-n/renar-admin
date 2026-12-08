/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 23:37:48.289540
+ Revised: 	2026/12/08 23:38:39.168032
*/

/*
 * How one committed install session ends, whichever comes first: Android's
 * answer, a quit, or the coroutine's cancellation (the 15-minute timeout).
 * A quit abandons the session only while its confirmation hasn't been
 * shown: once Android's window is up, the person decides there, and an
 * install they approved is never abandoned under them. Each end runs once.
 */
package com.breren.renar.admin.platform.install

/** One session's end; [release] unregisters the status receiver and abandons the session. */
internal class PendingInstall(
    private val release: () -> Unit,
    private val failCancelled: () -> Unit,
) {
    private var ended = false
    private var shown = false
    private var dropConfirmation: () -> Unit = {}

    /** The confirmation waits for the app's window; [drop] stops it from ever showing. */
    @Synchronized
    fun waitingForWindow(drop: () -> Unit) {
        dropConfirmation = drop
    }

    /** Android's window is up: from now on only the person ends this install. */
    @Synchronized
    fun confirmationShown() {
        shown = true
    }

    /** The app quit: abandons the session and fails the install as cancelled, unless the window was shown. */
    @Synchronized
    fun quit(): Boolean {
        if (ended || shown) return false
        end()
        failCancelled()
        return true
    }

    /** The waiting coroutine was cancelled: releases what is left; the coroutine needs no answer. */
    @Synchronized
    fun cancelled() {
        if (!ended) end()
    }

    /** Android answered (success or failure); false when the install already ended another way. */
    @Synchronized
    fun answered(): Boolean {
        if (ended) return false
        ended = true
        dropConfirmation()
        return true
    }

    private fun end() {
        ended = true
        dropConfirmation()
        release()
    }
}
