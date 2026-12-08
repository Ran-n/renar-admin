/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 19:51:10.579219
+ Revised: 	2026/12/08 19:51:10.579219
*/

/*
 * A scan stops without waiting on the main thread: the camera is unbound
 * before the reader's thread shuts down, and a provider not ready yet is
 * never waited for.
 */
package com.breren.renar.admin.platform.scanner

import org.junit.Assert.assertEquals
import org.junit.Test

class ScannerStopTest {
    private val steps = mutableListOf<String>()

    private val unbind = { steps += "unbind" }
    private val close = { steps += "close" }

    @Test
    fun `a ready provider is unbound before the reader closes`() {
        ScannerStop.stop(providerReady = true, unbind, close)
        assertEquals(listOf("unbind", "close"), steps)
    }

    @Test
    fun `a provider not ready yet is not waited for, only the reader closes`() {
        ScannerStop.stop(providerReady = false, unbind, close)
        assertEquals(listOf("close"), steps)
    }
}
