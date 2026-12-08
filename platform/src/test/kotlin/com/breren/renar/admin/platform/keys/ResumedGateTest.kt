/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 21:36:42.919257
+ Revised: 	2026/12/08 21:38:53.310509
*/

/*
 * An action that needs the window waits for it to be in front, runs once,
 * and can be dropped before it runs.
 */
package com.breren.renar.admin.platform.keys

import org.junit.Assert.assertEquals
import org.junit.Test

class ResumedGateTest {
    private val gate = ResumedGate<String>()
    private val ran = mutableListOf<String>()

    @Test
    fun `with a window in front the action runs at once`() {
        gate.resumed("main")
        gate.whenResumed { ran += it }
        assertEquals(listOf("main"), ran)
    }

    @Test
    fun `in the background the action waits for the next resume, then runs once`() {
        gate.resumed("main")
        gate.paused("main")
        gate.whenResumed { ran += it }
        assertEquals(emptyList<String>(), ran)

        gate.resumed("main")
        gate.paused("main")
        gate.resumed("main")
        assertEquals(listOf("main"), ran)
    }

    @Test
    fun `a dropped action never runs`() {
        val drop = gate.whenResumed { ran += it }
        drop()
        gate.resumed("main")
        assertEquals(emptyList<String>(), ran)
    }

    @Test
    fun `an older window pausing doesn't hide the newer one`() {
        gate.resumed("old")
        gate.resumed("new")
        gate.paused("old")
        gate.whenResumed { ran += it }
        assertEquals(listOf("new"), ran)
    }
}
