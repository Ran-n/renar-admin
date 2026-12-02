/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.706282
+ Revised: 	2026/12/01 11:18:07.706282
*/

/*
 * The flow into the panel, second part: unlocking, a removed phone, an
 * invalidated key, the session ending, locking, switching and forgetting
 * servers.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.Samples
import com.breren.renar.admin.model.session.ApiFailure
import com.breren.renar.admin.model.session.KeyProblem
import com.breren.renar.admin.model.session.NetworkFailure
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AccessSessionTest {
    private val harness = AccessHarness()
    private val controller = harness.controller
    private val stats = "https://panel.example.org/admin-path/stats"

    @Test
    fun `a later start asks to unlock and opens the panel`() {
        harness.paired(Samples.server())
        controller.start()

        assertEquals(AccessState.Open(Samples.prodAddress.home, 1), harness.state())
    }

    @Test
    fun `a start after process death returns to the saved page`() {
        harness.paired(Samples.server())
        controller.start(returnUrl = stats)

        assertEquals(AccessState.Open(stats, 1), harness.state())
    }

    @Test
    fun `a removed phone is told so and can pair again`() {
        harness.paired(Samples.server())
        harness.api.challengeFailure = ApiFailure.Refused
        controller.start()
        assertEquals(AccessState.Locked(Problem.PHONE_REMOVED), harness.state())

        controller.pairAgain()
        assertEquals(AccessState.Scanning, harness.state())
        assertTrue(harness.repository.saved.isEmpty)
        assertTrue(harness.keys.pairs.isEmpty())
    }

    @Test
    fun `an invalidated key asks to pair again`() {
        harness.repository.saved = harness.repository.saved.withPaired(Samples.server())
        controller.start()

        assertEquals(AccessState.Locked(Problem.KEY_INVALIDATED), harness.state())
    }

    @Test
    fun `a cancelled prompt can be retried`() {
        harness.paired(Samples.server())
        harness.keys.nextProblem = KeyProblem.CANCELLED
        controller.start()
        assertEquals(AccessState.Locked(Problem.CANCELLED), harness.state())

        harness.keys.nextProblem = null
        controller.unlock()
        assertEquals(AccessState.Open(Samples.prodAddress.home, 1), harness.state())
    }

    @Test
    fun `no network and a bad certificate each have their own problem`() {
        harness.paired(Samples.server())
        harness.api.challengeFailure = ApiFailure.Network(NetworkFailure.NO_NETWORK)
        controller.start()
        assertEquals(AccessState.Locked(Problem.NO_NETWORK), harness.state())

        harness.api.challengeFailure = ApiFailure.Network(NetworkFailure.CERTIFICATE)
        controller.unlock()
        assertEquals(AccessState.Locked(Problem.CERTIFICATE), harness.state())
    }

    @Test
    fun `an ended session signs in again and returns to the same page`() {
        harness.openProd()
        controller.pageShown(stats)
        controller.sessionEnded("https://panel.example.org/admin-path/settings")

        assertEquals(AccessState.Open("https://panel.example.org/admin-path/settings", 2), harness.state())
        assertEquals(2, harness.cookies.installed.size)
    }

    @Test
    fun `a lock clears the cookies and an unlock returns to the page that was open`() {
        harness.openProd()
        controller.pageShown(stats)
        controller.lock()

        assertEquals(AccessState.Locked(), harness.state())
        assertEquals(2, harness.cookies.clears)
        controller.unlock()
        assertEquals(AccessState.Open(stats, 2), harness.state())
    }

    @Test
    fun `switching servers ends the session and signs in to the other`() {
        val dev = Samples.server("dev", Samples.devAddress, cloudflare = null)
        harness.paired(dev, Samples.server())
        controller.start()
        harness.state()

        controller.select("dev")
        assertEquals(AccessState.Open(Samples.devAddress.home, 2), harness.state())
        assertEquals(
            "dev",
            harness.repository.saved.selected
                ?.id,
        )
        assertEquals(2, harness.cookies.clears)
    }

    @Test
    fun `selecting the open server changes nothing`() {
        harness.openProd()
        controller.select("prod")

        assertEquals(AccessState.Open(Samples.prodAddress.home, 1), harness.state())
        assertEquals(1, harness.cookies.clears)
    }

    @Test
    fun `forgetting the last server returns to the welcome screen`() {
        harness.openProd()
        controller.forget("prod")

        assertEquals(AccessState.Welcome(), harness.state())
        assertTrue(harness.keys.pairs.isEmpty())
    }

    @Test
    fun `cancelling a scan returns to the panel`() {
        harness.openProd()
        controller.scan()
        controller.cancelScan()

        assertTrue(harness.state() is AccessState.Open)
    }

    @Test
    fun `reload shows the page again`() {
        harness.openProd()
        controller.pageShown(stats)
        controller.reload()

        assertEquals(AccessState.Open(stats, 2), harness.state())
    }

    @Test
    fun `a page problem shows over the panel and a reload clears it`() {
        harness.openProd()
        controller.pageShown(stats)
        controller.pageProblem(Problem.SERVER_DOWN)
        assertEquals(AccessState.Open(Samples.prodAddress.home, 1, Problem.SERVER_DOWN), harness.state())

        controller.reload()
        assertEquals(AccessState.Open(stats, 2), harness.state())
    }

    @Test
    fun `a page problem outside the panel changes nothing`() {
        controller.start()
        controller.pageProblem(Problem.NO_NETWORK)

        assertEquals(AccessState.Welcome(), harness.state())
    }

    @Test
    fun `coming back after the timeout ends the session and signs in again to the same page`() {
        harness.openProd()
        controller.pageShown(stats)
        val clearsBefore = harness.cookies.clears
        controller.relock()

        assertEquals(AccessState.Open(stats, 2), harness.state())
        assertEquals(clearsBefore + 1, harness.cookies.clears)
    }

    @Test
    fun `a start ends any session left from before`() {
        harness.paired(Samples.server())
        controller.start()
        harness.state()

        assertEquals(1, harness.cookies.clears)
    }
}
