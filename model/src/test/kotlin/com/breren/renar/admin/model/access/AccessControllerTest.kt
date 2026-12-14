/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.576642
+ Revised: 	2026/12/14 19:34:29.272761
*/

/*
 * The flow into the panel, first part: first start, pairing and its
 * failures, storage failures and what reaches the log. Sessions, locking and
 * switching are in AccessSessionTest.kt.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.access.AccessHarness.Companion.INVITE
import com.breren.renar.admin.model.logging.LogLevel
import com.breren.renar.admin.model.session.ApiFailure
import kotlinx.coroutines.CompletableDeferred
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AccessControllerTest {
    private val harness = AccessHarness()
    private val controller = harness.controller

    @Test
    fun `first start asks to scan`() {
        controller.start()

        assertEquals(AccessState.Welcome(), harness.state())
    }

    @Test
    fun `scanning an invite pairs, saves the server and opens the panel signed in`() {
        controller.start()
        controller.scan()
        controller.scanned(INVITE)

        assertEquals(AccessState.Open("https://panel.example.org/admin-path/", 1), harness.state())
        val saved = harness.repository.saved.selected!!
        assertEquals(41, saved.deviceId)
        assertEquals(listOf(saved.id), harness.cookies.installed)
        assertEquals(
            listOf("pair https://panel.example.org/admin-path", "challenge 41", "session 41"),
            harness.api.calls,
        )
        assertTrue(harness.keys.pairs.containsKey(saved.keyAlias))
    }

    @Test
    fun `a code read while the camera is open pairs`() {
        controller.start()
        controller.scan()
        controller.codeRead(INVITE)

        assertEquals(AccessState.Open("https://panel.example.org/admin-path/", 1), harness.state())
    }

    @Test
    fun `a code that arrives after the scan was cancelled starts nothing`() {
        controller.start()
        controller.scan()
        controller.cancelScan()
        controller.codeRead(INVITE)

        assertEquals(AccessState.Welcome(), harness.state())
        assertTrue(harness.api.calls.isEmpty())
    }

    @Test
    fun `the signed message names the host, the device and the challenge`() {
        controller.start()
        controller.scanned(INVITE)
        harness.state()

        val signed =
            harness.keys.signed
                .single()
                .toString(Charsets.UTF_8)
        assertEquals("renar-admin-phone\u0000panel.example.org\u000041\u0000challenge-2", signed)
    }

    @Test
    fun `a bad code says why and offers to scan again`() {
        controller.start()
        controller.scanned("hello")

        assertEquals(AccessState.Welcome(Problem.NOT_AN_INVITE), harness.state())
        assertTrue(harness.api.calls.isEmpty())
    }

    @Test
    fun `leaving the pairing before it answers deletes the new key`() {
        harness.api.pairGate = CompletableDeferred()
        controller.start()
        controller.scanned(INVITE)
        assertEquals(AccessState.Pairing, harness.state())

        controller.scan()

        assertEquals(AccessState.Scanning, harness.state())
        assertTrue(harness.keys.pairs.isEmpty())
        assertTrue(harness.repository.saved.isEmpty)
    }

    @Test
    fun `a pairing that can't be saved deletes the new key`() {
        controller.start()
        harness.state()
        harness.repository.failing = true
        controller.scanned(INVITE)

        assertEquals(AccessState.Welcome(Problem.APP_FAILURE), harness.state())
        assertTrue(harness.keys.pairs.isEmpty())
    }

    @Test
    fun `a refused session cookie stops with a problem instead of signing in again and again`() {
        harness.cookies.refusing = true
        controller.start()
        controller.scanned(INVITE)

        assertEquals(AccessState.Locked(Problem.APP_FAILURE), harness.state())
        assertEquals(1, harness.api.calls.count { it.startsWith("session") })
        assertTrue(harness.sink.records.any { it.event == "step_failed_by_app" })
    }

    @Test
    fun `a refused pairing deletes the new key and says the code is no good`() {
        harness.api.pairFailure = ApiFailure.Refused
        controller.start()
        controller.scanned(INVITE)

        assertEquals(AccessState.Welcome(Problem.PAIRING_REFUSED), harness.state())
        assertTrue(harness.keys.pairs.isEmpty())
        assertTrue(harness.repository.saved.isEmpty)
    }

    @Test
    fun `a 422 is logged as the app's own bug`() {
        harness.api.pairFailure = ApiFailure.AppBug(422)
        controller.start()
        controller.scanned(INVITE)

        assertEquals(AccessState.Welcome(Problem.APP_FAILURE), harness.state())
        assertEquals(listOf("step_failed_by_app"), harness.sink.events(LogLevel.ERROR))
    }

    @Test
    fun `cancelling a scan on the first start returns to the welcome screen`() {
        controller.start()
        controller.scan()
        controller.cancelScan()

        assertEquals(AccessState.Welcome(), harness.state())
    }

    @Test
    fun `storage that can't be read is reported, not hidden`() {
        harness.repository.failing = true
        controller.start()

        assertEquals(AccessState.Welcome(Problem.APP_FAILURE), harness.state())
        assertEquals(listOf("servers_storage_failed"), harness.sink.events(LogLevel.ERROR))
    }

    @Test
    fun `no secret reaches the log, the admin path included`() {
        controller.start()
        controller.scanned(INVITE)
        harness.state()
        controller.lock()
        controller.unlock()
        harness.state()

        val text = harness.sink.allText()
        assertFalse("one-use" in text || "cf-s" in text || "challenge-" in text || "session-" in text, text)
        assertFalse("admin-path" in text, text)
        assertTrue("https://panel.example.org" in text, text)
    }
}
