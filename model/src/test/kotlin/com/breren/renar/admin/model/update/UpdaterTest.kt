/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.119423
+ Revised: 	2026/12/14 20:04:44.333907
*/

/*
 * The check and the proven install against two fake forges: wrong
 * signature, wrong checksum, truncated download, older version, cancel, and
 * that nothing is left behind. Which forge wins is ForgeCheckTest.kt.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.RecordingSink
import com.breren.renar.admin.model.TestClock
import com.breren.renar.admin.model.update.signature.TestSigner
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File

class UpdaterTest {
    @TempDir
    lateinit var folder: File

    private val signer = TestSigner()
    private val server = FakeReleaseServer(signer)
    private val installer = RecordingInstaller()
    private val clock = TestClock()
    private val sink = RecordingSink()
    private val copy =
        RunningCopy(BuildKind.Release(ReleaseTarget.ANDROID_UNIVERSAL), Version(1, 0, 0), listOf(signer.key))
    private val apk = ByteArray(300_000) { (it % 251).toByte() }

    private fun updater(limits: DownloadLimits = DownloadLimits()): Updater =
        Updater(
            copy,
            FakeReleaseServer.FORGES,
            server,
            VerifiedDownload(folder, clock, sink.logger(), limits),
            installer,
            sink.logger(),
        )

    private suspend fun offer(): ReleaseOffer = (updater().check(null, clock.now()) as UpdateStatus.Available).offer

    private suspend fun failure(
        offer: ReleaseOffer,
        updater: Updater = updater(),
    ): UpdateFailure = assertThrows<UpdateException> { updater.install(offer, CancelFlag()) { _, _ -> } }.failure

    @Test
    fun `a newer signed release installs and leaves no file`() =
        runTest {
            server.publish("1.1.0", apk)

            updater().install(offer(), CancelFlag()) { _, _ -> }

            assertEquals(apk.toList(), installer.installed.single().toList())
            assertTrue(folder.listFiles().isNullOrEmpty())
        }

    @Test
    fun `a source build never asks`() =
        runTest {
            val source =
                Updater(
                    RunningCopy(BuildKind.Source, Version(1, 0, 0), listOf(signer.key)),
                    FakeReleaseServer.FORGES,
                    server,
                    VerifiedDownload(folder, clock, sink.logger()),
                    installer,
                    sink.logger(),
                )

            assertEquals(UpdateStatus.SourceBuild, source.check(null, clock.now()))
            assertTrue(server.requests.isEmpty())
        }

    @Test
    fun `an older version is never offered`() =
        runTest {
            server.publish("0.9.0", apk)

            assertEquals(UpdateStatus.UpToDate(clock.now()), updater().check(null, clock.now()))
        }

    @Test
    fun `a stranger's signature installs nothing and never asks for the apk`() =
        runTest {
            server.publish("1.1.0", apk, signature = TestSigner().sign(apk, "1.1.0", ReleaseTarget.assetName("1.1.0")))

            assertEquals(UpdateFailure.NotSigned, failure(offer()))
            assertEquals(0, server.apkRequests())
            assertTrue(installer.installed.isEmpty())
        }

    @Test
    fun `a genuine signature for another version is refused before the download`() =
        runTest {
            server.publish("1.1.0", apk, signature = signer.sign(apk, "1.0.5", ReleaseTarget.assetName("1.1.0")))

            assertEquals(UpdateFailure.NotSigned, failure(offer()))
            assertEquals(0, server.apkRequests())
        }

    @Test
    fun `a missing signature or a malformed checksum file asks nothing more`() =
        runTest {
            server.publish("1.1.0", apk)
            val offer = offer()
            server.texts.remove(offer.signatureUrl)
            assertEquals(UpdateFailure.NotSigned, failure(offer))

            server.publish("1.1.0", apk)
            server.texts[offer.checksumUrl] = "not a hash"
            assertEquals(UpdateFailure.ChecksumMismatch, failure(offer))
            assertEquals(0, server.apkRequests())
        }

    @Test
    fun `bytes that differ from the checksum are refused and deleted`() =
        runTest {
            server.publish("1.1.0", apk)
            val offer = offer()
            server.apk = apk.copyOf().also { it[10] = (it[10] + 1).toByte() }

            assertEquals(UpdateFailure.ChecksumMismatch, failure(offer))
            assertTrue(folder.listFiles().isNullOrEmpty())
            assertTrue(installer.installed.isEmpty())
        }

    @Test
    fun `a right comment over a signature for other bytes is refused after the download`() =
        runTest {
            val name = ReleaseTarget.assetName("1.1.0")
            val other = "other bytes".toByteArray()
            val forOther = signer.sign(other, "1.1.0", name).lines()
            val forApk = signer.sign(apk, "1.1.0", name).lines()
            server.publish(
                "1.1.0",
                apk,
                signature = listOf(forOther[0], forOther[1], forApk[2], forApk[3]).joinToString("\n"),
            )

            assertEquals(UpdateFailure.NotSigned, failure(offer()))
        }

    @Test
    fun `a truncated download is refused and deleted`() =
        runTest {
            server.publish("1.1.0", apk)
            val offer = offer()
            server.apk = apk.copyOf(apk.size - 100)

            assertEquals(UpdateFailure.Network(NetworkReason.CutShort), failure(offer))
            assertTrue(folder.listFiles().isNullOrEmpty())
        }

    @Test
    fun `a dropped connection is refused and deleted`() =
        runTest {
            server.publish("1.1.0", apk)
            server.breakAfter = 1000

            assertEquals(UpdateFailure.Network(NetworkReason.ConnectionFailed), failure(offer()))
            assertTrue(folder.listFiles().isNullOrEmpty())
        }

    @Test
    fun `an unexpected failure mid-download leaves no partial file`() =
        runTest {
            server.publish("1.1.0", apk)
            val offer = offer()

            assertThrows<IllegalStateException> {
                updater().install(offer, CancelFlag()) { _, _ -> error("progress listener broke") }
            }

            assertTrue(folder.listFiles().isNullOrEmpty())
        }

    @Test
    fun `a declared size over the limit closes the download it refused`() =
        runTest {
            server.publish("1.1.0", apk)
            val small = updater(DownloadLimits(maxBytes = 10))
            assertEquals(UpdateFailure.Network(NetworkReason.TooLarge), failure(offer(), small))
            assertEquals(1, server.closedBodies)
        }

    @Test
    fun `a folder that can't hold the file is a storage failure, not a crash`() =
        runTest {
            server.publish("1.1.0", apk)
            val blocked = File(folder, "not-a-folder").apply { writeText("x") }
            val updater =
                Updater(
                    copy,
                    FakeReleaseServer.FORGES,
                    server,
                    VerifiedDownload(File(blocked, "updates"), clock, sink.logger()),
                    installer,
                    sink.logger(),
                )
            assertTrue(failure(offer(), updater) is UpdateFailure.Storage)
            assertEquals(1, server.closedBodies)
        }

    @Test
    fun `too large, declared or actual, is refused`() =
        runTest {
            server.publish("1.1.0", apk)
            val small = updater(DownloadLimits(maxBytes = 1000))
            assertEquals(UpdateFailure.Network(NetworkReason.TooLarge), failure(offer(), small))

            server.declaredLength = null
            assertEquals(UpdateFailure.Network(NetworkReason.TooLarge), failure(offer(), small))
            assertTrue(folder.listFiles().isNullOrEmpty())
        }

    @Test
    fun `cancel stops the download and leaves nothing`() =
        runTest {
            server.publish("1.1.0", apk)
            val cancel = CancelFlag()

            val error = assertThrows<UpdateException> { updater().install(offer(), cancel) { _, _ -> cancel.cancel() } }
            assertEquals(UpdateFailure.Cancelled, error.failure)
            assertTrue(folder.listFiles().isNullOrEmpty())
            assertTrue(installer.installed.isEmpty())
        }

    @Test
    fun `a download cancelled by the time its proof is checked never asks for the apk`() =
        runTest {
            server.publish("1.1.0", apk)
            val offer = offer()
            val cancel = CancelFlag().apply { cancel() }

            val error = assertThrows<UpdateException> { updater().install(offer, cancel) { _, _ -> } }

            assertEquals(UpdateFailure.Cancelled, error.failure)
            assertEquals(0, server.apkRequests())
        }

    @Test
    fun `an install nobody confirms fails after the timeout, so it can be tried again`() =
        runTest {
            server.publish("1.1.0", apk)
            installer.gate = CompletableDeferred()

            assertEquals(UpdateFailure.Install(InstallReason.NOT_CONFIRMED), failure(offer()))
            assertTrue(folder.listFiles().isNullOrEmpty())
            assertTrue(installer.installed.isEmpty())
            assertTrue(installer.cancelled, "the timeout cancels the waiting installer, which abandons its session")
            assertTrue(sink.records.any { it.event == "install_not_confirmed" })
        }

    @Test
    fun `a refused install is reported and the file deleted`() =
        runTest {
            server.publish("1.1.0", apk)
            installer.failure = InstallReason.REFUSED

            assertEquals(UpdateFailure.Install(InstallReason.REFUSED), failure(offer()))
            assertTrue(folder.listFiles().isNullOrEmpty())
        }

    @Test
    fun `progress is reported once per percent`() =
        runTest {
            server.publish("1.1.0", apk)
            val reports = mutableListOf<Long>()

            updater().install(offer(), CancelFlag()) { received, _ -> reports += received }
            assertTrue(reports.size in 2..101, "${reports.size} reports")
            assertEquals(apk.size.toLong(), reports.last())
        }
}
