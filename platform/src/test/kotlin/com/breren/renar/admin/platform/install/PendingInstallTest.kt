/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 23:38:38.686344
+ Revised: 	2026/12/08 23:38:39.290324
*/

/*
 * How a committed install ends: a quit abandons it only before Android's
 * window shows, a cancellation (the timeout) always releases it, and each
 * end happens once, so the waiting coroutine is answered once.
 */
package com.breren.renar.admin.platform.install

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingInstallTest {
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
        pending.confirmationShown()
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
}
