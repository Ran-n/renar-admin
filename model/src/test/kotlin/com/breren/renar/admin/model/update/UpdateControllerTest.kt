/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.092150
+ Revised: 	2026/12/09 00:53:45.303630
*/

/*
 * The update banner and status line: automatic schedule, skip, hide, a
 * failed check keeping a known offer, and leftover cleanup.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.update.signature.TestSigner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.time.Duration

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateControllerTest : UpdateControllerFixture() {
    @Test
    fun `opening the app checks and shows the offer`() {
        server.publish("1.1.0", ByteArray(10))
        val controller = controller()
        controller.checkIfDue()

        val view = controller.settled()
        assertTrue(view.status is UpdateStatus.Available)
        assertEquals(Version(1, 1, 0), (view.banner as UpdateBanner.Offer).offer.version)
        assertEquals(clock.now(), store.settings.lastCheck)
    }

    /** Moves the app's clock and the test's virtual time together, running what falls due. */
    private fun passes(time: Duration) {
        clock.advance(time)
        scope.testScheduler.advanceTimeBy(time.toMillis())
        scope.testScheduler.runCurrent()
    }

    @Test
    fun `the schedule checks a minute after opening, then once a day while the app lives`() {
        server.publish("1.0.0", ByteArray(10))
        val schedule = UpdateSchedule(controller(), scope)
        schedule.start()
        schedule.start() // a second open of the window adds no second timer

        passes(Duration.ofSeconds(59))
        assertEquals(0, server.requests.size)
        passes(Duration.ofSeconds(2))
        assertEquals(2, server.requests.size, "one check asks both forges")

        passes(Duration.ofHours(23))
        assertEquals(2, server.requests.size)
        passes(Duration.ofHours(2))
        assertEquals(4, server.requests.size)
        schedule.stop()
    }

    @Test
    fun `after a failed scheduled check the next one is an hour later`() {
        FakeReleaseServer.FORGES.forEach { server.failures[it.name] = UpdateFailure.Network(NetworkReason.TimedOut) }
        val schedule = UpdateSchedule(controller(), scope)
        schedule.start()
        passes(Duration.ofSeconds(61))
        assertEquals(2, server.requests.size)

        passes(Duration.ofHours(1))
        assertEquals(4, server.requests.size)
        schedule.stop()
    }

    @Test
    fun `quitting stops the schedule`() {
        server.publish("1.0.0", ByteArray(10))
        val schedule = UpdateSchedule(controller(), scope)
        schedule.start()
        schedule.stop()

        passes(Duration.ofDays(2))
        assertEquals(0, server.requests.size)
    }

    @Test
    fun `the schedule checks nothing when automatic checks are off`() {
        val controller = controller()
        controller.checkOnlyByHand()
        val schedule = UpdateSchedule(controller, scope)
        schedule.start()

        passes(Duration.ofDays(2))
        assertEquals(0, server.requests.size)
        schedule.stop()
    }

    @Test
    fun `no second automatic check within a day`() {
        server.publish("1.0.0", ByteArray(10))
        val controller = controller()
        controller.checkIfDue()
        controller.settled()
        clock.advance(Duration.ofHours(23))
        controller.checkIfDue()
        controller.settled()
        assertEquals(2, server.requests.size, "one check asks both forges")

        clock.advance(Duration.ofHours(2))
        controller.checkIfDue()
        controller.settled()
        assertEquals(4, server.requests.size)
    }

    @Test
    fun `after a failed check now the banner's install still installs the known offer`() {
        server.publish("1.1.0", ByteArray(10))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        FakeReleaseServer.FORGES.forEach { server.failures[it.name] = UpdateFailure.Network(NetworkReason.TimedOut) }
        controller.checkNow()
        val view = controller.settled()
        assertTrue(view.status is UpdateStatus.Failed)
        assertEquals(Version(1, 1, 0), (view.banner as UpdateBanner.Offer).offer.version)
        assertEquals(Version(1, 1, 0), view.offer?.version, "About's Install update follows the known offer")

        controller.update()
        controller.settled()
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `after a failed check now the banner's skip still skips the known offer`() {
        server.publish("1.1.0", ByteArray(10))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        FakeReleaseServer.FORGES.forEach { server.failures[it.name] = UpdateFailure.Network(NetworkReason.TimedOut) }
        controller.checkNow()
        controller.settled()

        controller.skip()
        val view = controller.settled()
        assertEquals("1.1.0", store.settings.skippedVersion)
        assertTrue(view.status is UpdateStatus.Skipped)
        assertNull(view.banner)
    }

    @Test
    fun `install or skip with no offer known says so in the log`() {
        val controller = controller()
        controller.update()
        controller.skip()
        controller.settled()
        assertTrue(sink.records.any { it.event == "update_without_offer" })
        assertTrue(sink.records.any { it.event == "skip_without_offer" })
    }

    @Test
    fun `a failed automatic check retries after an hour and keeps a known offer`() {
        server.publish("1.1.0", ByteArray(10))
        val controller = controller()
        controller.checkIfDue()
        controller.settled()
        FakeReleaseServer.FORGES.forEach { server.failures[it.name] = UpdateFailure.Network(NetworkReason.TimedOut) }
        clock.advance(Duration.ofHours(25))
        controller.checkIfDue()

        assertTrue(controller.settled().status is UpdateStatus.Available)
        clock.advance(Duration.ofMinutes(30))
        controller.checkIfDue()
        controller.settled()
        assertEquals(4, server.requests.size)
    }

    @Test
    fun `check now shows a failure`() {
        FakeReleaseServer.FORGES.forEach { server.failures[it.name] = UpdateFailure.Network(NetworkReason.TimedOut) }
        val controller = controller()
        controller.checkNow()

        val timedOut = UpdateFailure.Network(NetworkReason.TimedOut)
        val reasons = FakeReleaseServer.FORGES.map { SourceFailure(it.name, timedOut) }
        assertEquals(UpdateStatus.Failed(UpdateFailure.AllSources(reasons)), controller.settled().status)
    }

    @Test
    fun `automatic checks can be turned off and are saved`() {
        val controller = controller()
        controller.checkOnlyByHand()
        controller.checkIfDue()

        controller.settled()
        assertTrue(server.requests.isEmpty())
        assertEquals(false, store.settings.checkAutomatically)
    }

    @Test
    fun `a skipped version stays quiet and can be offered again`() {
        server.publish("1.1.0", ByteArray(10))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        controller.skip()

        assertEquals(UpdateStatus.Skipped(Version(1, 1, 0), clock.now()), controller.settled().status)
        assertEquals("1.1.0", store.settings.skippedVersion)
        controller.stopSkipping()
        assertTrue(controller.settled().status is UpdateStatus.Available)
    }

    @Test
    fun `hiding the banner keeps it hidden for that version`() {
        server.publish("1.1.0", ByteArray(10))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        controller.hideBanner()
        controller.checkNow()

        assertNull(controller.settled().banner)
    }

    @Test
    fun `update installs and a wrong signature shows a failure banner`() {
        val apk = ByteArray(5000) { it.toByte() }
        server.publish("1.1.0", apk)
        val controller = controller()
        controller.checkNow()
        controller.settled()
        controller.update()
        assertNull(controller.settled().banner)
        assertEquals(1, installer.installed.size)

        server.publish("1.1.0", apk, signature = TestSigner().sign(apk, "1.1.0", ReleaseTarget.assetName("1.1.0")))
        controller.update()
        assertEquals(UpdateBanner.Failed(Version(1, 1, 0), UpdateFailure.NotSigned), controller.settled().banner)
    }

    @Test
    fun `an unexpected installer error shows a failure banner instead of closing the app`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        installer.crash = IllegalStateException("no space left")
        controller.update()
        val banner = controller.settled().banner
        assertEquals(UpdateBanner.Failed(Version(1, 1, 0), UpdateFailure.Install(InstallReason.FAILED)), banner)
        assertTrue(sink.records.any { it.event == "update_failed_unexpectedly" })
    }

    @Test
    fun `a check during a download neither cancels it nor replaces its banner`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        val gate = CompletableDeferred<Unit>()
        installer.gate = gate
        controller.update()
        controller.checkNow()
        assertEquals(UpdateBanner.Installing(Version(1, 1, 0)), controller.running().banner)
        gate.complete(Unit)
        assertNull(controller.settled().banner)
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `once downloaded the banner says it is installing, and a late cancel stops nothing`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        val gate = CompletableDeferred<Unit>()
        installer.gate = gate
        controller.update()
        assertEquals(UpdateBanner.Installing(Version(1, 1, 0)), controller.running().banner)
        controller.cancel()
        gate.complete(Unit)
        assertNull(controller.settled().banner)
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `an install Android refuses shows its reason, not the installer's words`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        installer.failure = InstallReason.NO_SPACE
        controller.update()
        val banner = controller.settled().banner
        assertEquals(UpdateBanner.Failed(Version(1, 1, 0), UpdateFailure.Install(InstallReason.NO_SPACE)), banner)
    }

    @Test
    fun `a second tap on update while one runs starts no second download`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        val gate = CompletableDeferred<Unit>()
        installer.gate = gate
        controller.update()
        controller.running()
        controller.update()
        gate.complete(Unit)
        controller.settled()
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `a source build shows no updater and asks nobody`() {
        val controller = controller(BuildKind.Source)
        controller.checkIfDue()
        controller.checkNow()

        assertEquals(UpdateStatus.SourceBuild, controller.settled().status)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun `leftovers older than 40 minutes are swept, others stay`() {
        val old = File(folder, "${UpdateFolder.PREFIX}1.apk").apply { writeText("x") }
        val young = File(folder, "${UpdateFolder.PREFIX}2.apk").apply { writeText("x") }
        val other = File(folder, "keep.txt").apply { writeText("x") }
        old.setLastModified(clock.now().minus(Duration.ofMinutes(41)).toEpochMilli())
        young.setLastModified(clock.now().minus(Duration.ofMinutes(10)).toEpochMilli())
        other.setLastModified(0)

        assertEquals(1, UpdateFolder.sweep(folder, clock, sink.logger()))
        assertEquals(setOf(young.name, other.name), folder.list()!!.toSet())
    }
}
