/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 23:38:38.686344
+ Revised: 	2026/12/09 01:04:36.387354
*/

/*
 * How a committed install ends: a quit abandons it only before Android's
 * window shows, a cancellation (the timeout) always releases it, and each
 * end happens once, so the waiting coroutine is answered once; a quit
 * after an install began is seen at once, and abandons a session written
 * after it instead of committing it.
 */
package com.breren.renar.admin.model.update

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InstallSessionTest {
    private val steps = mutableListOf<String>()
    private val pending = PendingInstall(release = { steps += "release" }, failCancelled = { steps += "cancelled" })

    init {
        pending.waitingForWindow { steps += "drop" }
    }

    @Test
    fun `a quit before the window shows drops it, abandons the session and fails the install once`() {
        assertTrue(pending.quit())
        assertFalse(pending.quit())
        assertFalse(pending.answered())
        assertEquals(listOf("drop", "release", "cancelled"), steps)
    }

    @Test
    fun `a quit once the window is up leaves the install to the person`() {
        assertEquals(QuitResult.STOPPED, pending.quitResult())
        pending.confirmationShown()
        assertEquals(QuitResult.LEFT_TO_ANDROID, pending.quitResult())
        assertFalse(pending.quit())
        assertEquals(emptyList<String>(), steps)
        assertTrue(pending.answered())
    }

    @Test
    fun `a cancellation releases the session without answering the cancelled coroutine`() {
        pending.confirmationShown()
        pending.cancelled()
        pending.cancelled()
        assertEquals(listOf("drop", "release"), steps)
        assertFalse(pending.answered())
    }

    @Test
    fun `after Android's answer neither a quit nor a cancellation touches the session`() {
        assertTrue(pending.answered())
        assertFalse(pending.quit())
        pending.cancelled()
        assertEquals(listOf("drop"), steps)
    }

    @Test
    fun `a quit is seen by an install that began before it, at once`() {
        val quits = InstallQuits()
        val ticket = quits.begin()
        assertFalse(ticket.quitSince)
        quits.quit()
        assertTrue(ticket.quitSince)
    }

    @Test
    fun `a quit before an install began isn't that install's`() {
        val quits = InstallQuits()
        quits.quit()
        assertFalse(quits.begin().quitSince)
    }

    @Test
    fun `a confirmation asked for after a quit is never shown, and the session is abandoned`() {
        val quits = InstallQuits()
        val ticket = quits.begin()
        assertTrue(ticket.allowsConfirmation(pending))
        assertEquals(emptyList<String>(), steps)

        quits.quit()
        assertFalse(ticket.allowsConfirmation(pending))
        assertEquals(listOf("drop", "release", "cancelled"), steps)
    }

    @Test
    fun `a session written after a quit is abandoned, not committed`() {
        val quits = InstallQuits()
        val ticket = quits.begin()
        ticket.checkBeforeCommit { steps += "abandon" }
        assertEquals(emptyList<String>(), steps)

        quits.quit()
        val error = assertThrows(UpdateException::class.java) { ticket.checkBeforeCommit { steps += "abandon" } }
        assertEquals(UpdateFailure.Cancelled, error.failure)
        assertEquals(listOf("abandon"), steps)
    }
}
