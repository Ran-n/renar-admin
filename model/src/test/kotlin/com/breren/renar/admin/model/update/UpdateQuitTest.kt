/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/09 00:52:44.371353
+ Revised: 	2026/12/09 01:04:36.422946
*/

/*
 * Quitting the app while an update runs: a download stops and deletes its
 * file, an install whose confirmation hasn't shown is abandoned (also one
 * still being written), one the person sees is left to Android, and the
 * banner afterwards offers what its buttons install.
 */
package com.breren.renar.admin.model.update

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateQuitTest : UpdateControllerFixture() {
    @Test
    fun `quitting during a download cancels it, deletes the file and installs nothing`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        controller.update() // launched, not yet run: the quit lands while it downloads

        controller.quit()
        val view = controller.settled()

        assertTrue(installer.installed.isEmpty())
        assertTrue(folder.listFiles().isNullOrEmpty())
        assertTrue(view.banner is UpdateBanner.Offer)
        assertTrue(sink.records.any { it.event == "update_quit" && it.fields["result"] == QuitResult.STOPPED })
    }

    /** Checks, then starts installing 1.1.0 and stops at Android's confirmation. */
    private fun installingAtConfirmation(): UpdateController {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        installer.gate = CompletableDeferred()
        controller.update()
        assertEquals(UpdateBanner.Installing(Version(1, 1, 0)), controller.running().banner)
        return controller
    }

    private fun waitsOutTheQuit() {
        scope.testScheduler.advanceTimeBy(UpdateController.QUIT_WAIT.toMillis() + 1)
        scope.testScheduler.runCurrent()
    }

    /** The next install doesn't wait for a confirmation (the quit already answered the last one). */
    private fun confirmsAtOnce() {
        installer.gate = null
    }

    @Test
    fun `quitting before the confirmation shows abandons the install and offers the version again`() {
        val controller = installingAtConfirmation()

        controller.quit()
        controller.running()

        assertEquals(1, installer.quits)
        assertTrue(installer.installed.isEmpty())
        assertTrue(folder.listFiles().isNullOrEmpty())
        assertEquals(Version(1, 1, 0), (controller.view.value.banner as UpdateBanner.Offer).offer.version)
        waitsOutTheQuit()
        assertTrue(sink.records.none { it.event == "update_still_running_after_quit" })
    }

    @Test
    fun `a quit that doesn't end the update within the wait is reported`() {
        val controller = installingAtConfirmation()
        installer.ignoresQuit = true

        controller.quit()
        controller.running()
        assertTrue(sink.records.none { it.event == "update_still_running_after_quit" })
        waitsOutTheQuit()

        assertTrue(sink.records.any { it.event == "update_still_running_after_quit" })
        installer.gate!!.complete(Unit)
        controller.running()
    }

    @Test
    fun `a version hidden with the banner's x stays hidden after a cancelled install`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        controller.hideBanner()

        controller.update() // from About
        controller.cancel()

        assertNull(controller.settled().banner)
        assertTrue(installer.installed.isEmpty())
    }

    @Test
    fun `after a quit the banner's install and skip act on the version it shows`() {
        val controller = installingAtConfirmation()
        controller.quit()
        controller.running()
        confirmsAtOnce()

        controller.update()
        controller.settled()
        assertEquals(5000, installer.installed.single().size)

        val skipping = installingAtConfirmation()
        skipping.quit()
        skipping.skip()
        assertEquals("1.1.0", store.settings.skippedVersion)
    }

    @Test
    fun `after a quit with a newer version found meanwhile, the banner shows it and its buttons act on it`() {
        val controller = installingAtConfirmation()
        server.publish("1.2.0", ByteArray(6000))
        controller.checkNow()
        assertEquals(Version(1, 2, 0), controller.running().offer?.version)

        controller.quit()
        assertEquals(Version(1, 2, 0), (controller.running().banner as UpdateBanner.Offer).offer.version)
        confirmsAtOnce()
        controller.update()
        controller.settled()
        assertEquals(6000, installer.installed.single().size)
        controller.skip()
        assertEquals("1.2.0", store.settings.skippedVersion)
    }

    @Test
    fun `after a quit with no offer known any more, there is no banner to tap`() {
        val controller = installingAtConfirmation()
        server.publish("1.0.0", ByteArray(10))
        controller.checkNow()
        assertNull(controller.running().offer)

        controller.quit()
        assertNull(controller.running().banner)
        controller.update()
        assertTrue(sink.records.any { it.event == "update_without_offer" })
    }

    @Test
    fun `quitting while the person has Android's window leaves the install to Android, with no warning`() {
        val controller = installingAtConfirmation()
        installer.showConfirmation()

        controller.quit()
        waitsOutTheQuit()

        assertFalse(installer.cancelled, "an install the person sees is never cancelled")
        assertTrue(sink.records.any { it.event == "update_quit" && it.fields["result"] == QuitResult.LEFT_TO_ANDROID })
        assertTrue(sink.records.none { it.event == "update_still_running_after_quit" })
        installer.gate!!.complete(Unit)
        controller.running()
        assertEquals(1, installer.installed.size)
    }

    @Test
    fun `a quit while the session is being written abandons it instead of committing`() {
        server.publish("1.1.0", ByteArray(5000))
        val controller = controller()
        controller.checkNow()
        controller.settled()
        val writing = CompletableDeferred<Unit>()
        installer.writing = writing
        controller.update()
        controller.running()

        controller.quit()
        writing.complete(Unit)
        controller.running()

        assertTrue(installer.abandonedBeforeCommit)
        assertTrue(installer.installed.isEmpty())
        assertTrue(controller.view.value.banner is UpdateBanner.Offer)
    }

    @Test
    fun `quitting with nothing running does nothing`() {
        val controller = controller()
        controller.quit()
        controller.settled()
        assertTrue(sink.records.none { it.event == "update_quit" })
    }
}
