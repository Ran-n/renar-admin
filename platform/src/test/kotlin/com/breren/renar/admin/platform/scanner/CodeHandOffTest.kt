/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/14 19:29:24.081896
+ Revised: 	2026/12/14 19:29:24.081896
*/

/*
 * The first code read reaches the main thread once, and a scan cancelled
 * between the read and the hand-off never hands it over.
 */
package com.breren.renar.admin.platform.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeHandOffTest {
    private val queued = mutableListOf<Runnable>()
    private val handed = mutableListOf<String>()
    private val handOff = CodeHandOff({ queued += it }, { handed += it })

    private fun runMainThread() = queued.toList().also { queued.clear() }.forEach(Runnable::run)

    @Test
    fun `the first code is handed over once`() {
        assertTrue(handOff.offer("first"))
        assertFalse(handOff.offer("second"))
        runMainThread()
        assertEquals(listOf("first"), handed)
        assertTrue(handOff.isDone)
    }

    @Test
    fun `a scan stopped before the hand-off runs keeps the code`() {
        handOff.offer("read just before cancel")
        handOff.stop()
        runMainThread()
        assertEquals(emptyList<String>(), handed)
    }

    @Test
    fun `a stopped scan takes no code`() {
        handOff.stop()
        assertFalse(handOff.offer("late"))
        assertTrue(handOff.isDone)
        assertEquals(emptyList<Runnable>(), queued)
    }
}
