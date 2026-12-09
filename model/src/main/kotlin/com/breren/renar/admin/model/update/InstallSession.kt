/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 23:37:48.289540
+ Revised: 	2026/12/09 01:04:36.281202
*/

/*
 * The rules of one install session, apart from Android so they run on the
 * JVM (PackageInstallerAppInstaller and the tests' installer use them):
 * how a committed session ends, whichever comes first (Android's answer,
 * a quit, the coroutine's cancellation), and whether a quit came after an
 * install began. A quit abandons a session only while its confirmation
 * hasn't been shown: once Android's window is up the person decides
 * there, and an install they approved is never abandoned under them.
 */
package com.breren.renar.admin.model.update

import java.util.concurrent.atomic.AtomicInteger

/** What a quit did to a running install. */
enum class QuitResult {
    /** Nothing is left running under the person: no install, or it was abandoned. */
    STOPPED,

    /** Android's window is up (or was approved): the install is the person's to finish. */
    LEFT_TO_ANDROID,
}

/**
 * Counts the app's quits, so an install can tell whether one came after it began: [begin] reads the
 * count on the calling thread, with no hop to another, so no quit can fall between.
 */
class InstallQuits {
    private val count = AtomicInteger()

    fun quit() {
        count.incrementAndGet()
    }

    fun begin(): Ticket = Ticket(count.get())

    /** One install's view of the quits. */
    inner class Ticket internal constructor(
        private val at: Int,
    ) {
        val quitSince: Boolean
            get() = count.get() != at

        /**
         * Android asks for the person's confirmation of [pending]: true to show it; after a quit, false,
         * and the session is abandoned instead (it would pop up out of nowhere once the app is gone).
         */
        fun allowsConfirmation(pending: PendingInstall): Boolean {
            if (!quitSince) return true
            pending.quit()
            return false
        }

        /** Before committing a written session: after a quit, [abandon] it and end as Cancelled. */
        fun checkBeforeCommit(abandon: () -> Unit) {
            if (!quitSince) return
            abandon()
            throw UpdateException(UpdateFailure.Cancelled)
        }
    }
}

/** How one committed session ends; [release] unregisters what waits for Android and abandons the session. */
class PendingInstall(
    private val release: () -> Unit,
    private val failCancelled: () -> Unit,
) {
    private var ended = false
    private var shown = false
    private var dropConfirmation: () -> Unit = {}

    /** Android's window is up and the install hasn't ended: only the person ends it now. */
    val leftToPerson: Boolean
        @Synchronized get() = shown && !ended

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

    /** What a quit now leaves: [QuitResult.LEFT_TO_ANDROID] while the person has the window. */
    fun quitResult(): QuitResult = if (leftToPerson) QuitResult.LEFT_TO_ANDROID else QuitResult.STOPPED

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
