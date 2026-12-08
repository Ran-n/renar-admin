/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.799625
+ Revised: 	2026/12/08 20:37:27.814048
*/

/*
 * Lock timing: more than five minutes away locks.
 */
package com.breren.renar.admin.model.lock

import com.breren.renar.admin.model.TestClock
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration

class LockPolicyTest {
    private val clock = TestClock()
    private val policy = LockPolicy(clock)

    @Test
    fun `coming back within five minutes stays open`() {
        policy.wentToBackground()
        clock.advance(Duration.ofMinutes(5))

        assertFalse(policy.cameBackNeedsLock())
    }

    @Test
    fun `reopening a closed app locks even within five minutes, once`() {
        policy.closed()
        policy.wentToBackground()
        clock.advance(Duration.ofSeconds(2))

        assertTrue(policy.cameBackNeedsLock())
        policy.wentToBackground()
        assertFalse(policy.cameBackNeedsLock())
    }

    @Test
    fun `coming back after more than five minutes locks`() {
        policy.wentToBackground()
        clock.advance(Duration.ofMinutes(5).plusSeconds(1))

        assertTrue(policy.cameBackNeedsLock())
    }

    @Test
    fun `coming back without having left never locks`() {
        clock.advance(Duration.ofHours(1))

        assertFalse(policy.cameBackNeedsLock())
    }

    @Test
    fun `each absence is counted once`() {
        policy.wentToBackground()
        clock.advance(Duration.ofMinutes(10))
        policy.cameBackNeedsLock()

        assertFalse(policy.cameBackNeedsLock())
    }

    @Test
    fun `the timeout can be set`() {
        val short = LockPolicy(clock, Duration.ofSeconds(1))
        short.wentToBackground()
        clock.advance(Duration.ofSeconds(2))

        assertTrue(short.cameBackNeedsLock())
    }
}
