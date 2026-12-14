/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.969125
+ Revised: 	2026/12/14 19:35:33.980231
*/

/*
 * The check asks GitHub and GitLab at once: the newest version either
 * offers wins, a tie goes to GitHub, one forge down doesn't hide the other,
 * both down names both reasons, a hanging forge times out, and an answer
 * is read the way each forge writes it.
 */
package com.breren.renar.admin.model.update

import com.breren.renar.admin.model.RecordingSink
import com.breren.renar.admin.model.TestClock
import com.breren.renar.admin.model.update.signature.TestSigner
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.File

class ForgeCheckTest {
    private val signer = TestSigner()
    private val server = FakeReleaseServer(signer)
    private val clock = TestClock()
    private val sink = RecordingSink()
    private val apk = ByteArray(1000) { it.toByte() }
    private val copy =
        RunningCopy(BuildKind.Release(ReleaseTarget.ANDROID_UNIVERSAL), Version(1, 0, 0), listOf(signer.key))

    private fun updater(source: UpdateSource): Updater =
        Updater(
            copy,
            FakeReleaseServer.FORGES,
            source,
            VerifiedDownload(File("unused"), clock, sink.logger()),
            RecordingInstaller(),
            sink.logger(),
        )

    private suspend fun check(source: UpdateSource = server) = updater(source).check(null, clock.now())

    private suspend fun offered(): ReleaseOffer = (check() as UpdateStatus.Available).offer

    @Test
    fun `both forges are asked and the newest wins`() =
        runTest {
            server.publish("1.1.0", apk, forges = listOf(Forges.GITHUB))
            server.publish("1.2.0", apk, forges = listOf(Forges.GITLAB))

            val offer = offered()

            assertEquals(Version(1, 2, 0), offer.version)
            assertEquals("GitLab", offer.source)
            assertEquals(listOf("GitHub", "GitLab"), server.requests.sorted())
        }

    @Test
    fun `a pre-release this copy doesn't take never hides the other forge's stable release`() =
        runTest {
            server.publish("1.2.0-rc.1", apk, forges = listOf(Forges.GITLAB))
            server.publish("1.1.0", apk, forges = listOf(Forges.GITHUB))

            val offer = offered()

            assertEquals(Version(1, 1, 0), offer.version)
            assertEquals("GitHub", offer.source)
        }

    @Test
    fun `a forge that crashes doesn't hide the other forge's offer`() =
        runTest {
            server.publish("1.1.0", apk)
            val crashingGitLab =
                object : UpdateSource by server {
                    override suspend fun latest(forge: Forge): String {
                        check(forge.name != "GitLab") { "a bug in the GitLab reader" }
                        return server.latest(forge)
                    }
                }

            val offer = (check(crashingGitLab) as UpdateStatus.Available).offer

            assertEquals("GitHub", offer.source)
            assertEquals(Version(1, 1, 0), offer.version)
            assertTrue(sink.records.any { it.event == "source_failed_unexpectedly" })
        }

    @Test
    fun `a newer release without a full build says so instead of up to date`() =
        runTest {
            server.publish("1.1.0", apk)
            val name = ReleaseTarget.assetName("1.1.0")
            FakeReleaseServer.FORGES.forEach { forge ->
                server.answers[forge.name] = server.answers.getValue(forge.name).replace("$name.minisig", "$name.sig")
            }

            assertEquals(UpdateStatus.NoBuild(Version(1, 1, 0), clock.now()), check())
        }

    @Test
    fun `an older complete build is still offered when a newer one has no build yet`() =
        runTest {
            server.publish("1.1.0", apk, forges = listOf(Forges.GITHUB))
            server.publish("1.2.0", apk, forges = listOf(Forges.GITLAB))
            val name = ReleaseTarget.assetName("1.2.0")
            server.answers["GitLab"] = server.answers.getValue("GitLab").replace("$name.minisig", "$name.sig")

            assertEquals(Version(1, 1, 0), offered().version)
        }

    @Test
    fun `a release without a build that isn't newer is just up to date`() =
        runTest {
            server.publish("1.0.0", apk)
            val name = ReleaseTarget.assetName("1.0.0")
            FakeReleaseServer.FORGES.forEach { forge ->
                server.answers[forge.name] = server.answers.getValue(forge.name).replace("$name.minisig", "$name.sig")
            }

            assertEquals(UpdateStatus.UpToDate(clock.now()), check())
        }

    @Test
    fun `a tie goes to GitHub`() =
        runTest {
            server.publish("1.1.0", apk)

            assertEquals("GitHub", offered().source)
        }

    @Test
    fun `one forge down does not hide the other`() =
        runTest {
            server.publish("1.1.0", apk)
            server.failures["GitHub"] = UpdateFailure.Network(NetworkReason.ServerAnswered(TOO_MANY))

            assertEquals("GitLab", offered().source)
        }

    @Test
    fun `both down names both reasons in order`() =
        runTest {
            server.failures["GitHub"] = UpdateFailure.Network(NetworkReason.ServerAnswered(TOO_MANY))
            server.failures["GitLab"] = UpdateFailure.Network(NetworkReason.TimedOut)

            val expected =
                UpdateFailure.AllSources(
                    listOf(
                        SourceFailure("GitHub", UpdateFailure.Network(NetworkReason.ServerAnswered(TOO_MANY))),
                        SourceFailure("GitLab", UpdateFailure.Network(NetworkReason.TimedOut)),
                    ),
                )
            assertEquals(UpdateStatus.Failed(expected), check())
        }

    @Test
    fun `a hanging forge times out and the other still counts`() =
        runTest {
            server.publish("1.1.0", apk)
            val hanging =
                object : UpdateSource by server {
                    override suspend fun latest(forge: Forge): String =
                        if (forge == Forges.GITHUB) awaitCancellation() else server.latest(forge)
                }

            val status = check(hanging) as UpdateStatus.Available

            assertEquals("GitLab", status.offer.source)
        }

    @Test
    fun `an unreadable answer names the field`() =
        runTest {
            server.answers["GitHub"] = """{"tag_name":"v1.1.0","html_url":"https://github.com/r"}"""
            server.answers["GitLab"] = """{"tag_name":"v1.1.0","assets":{"links":[]}}"""

            val reasons = ((check() as UpdateStatus.Failed).failure as UpdateFailure.AllSources).reasons
            assertEquals(UpdateFailure.BadAnswer("missing field: assets"), reasons[0].failure)
            assertEquals(UpdateFailure.BadAnswer("missing field: _links.self"), reasons[1].failure)
        }

    @Test
    fun `a release without its signature is no offer`() {
        val name = ReleaseTarget.assetName("1.1.0")
        val answer =
            FakeReleaseServer
                .answer(Forges.GITHUB, "1.1.0", name, "${FakeReleaseServer.FILES}/$name")
                .replace("$name.minisig", "$name.sig")

        assertNull(ReleaseOfferReader.read(Forges.GITHUB, answer))
    }

    @Test
    fun `tags read with or without a v, and GitLab falls back to url`() {
        val name = ReleaseTarget.assetName("2.0.0")
        val links =
            listOf(name, "$name.b3", "$name.minisig").joinToString(",") { """{"name":"$it","url":"https://f/$it"}""" }
        val answer = """{"tag_name":"2.0.0","_links":{"self":"https://p"},"assets":{"links":[$links]}}"""

        val offer = ReleaseOfferReader.read(Forges.GITLAB, answer)!!

        assertEquals(Version(2, 0, 0), offer.version)
        assertEquals("https://f/$name.minisig", offer.signatureUrl)
    }

    @Test
    fun `a tag that is not a version is refused`() {
        assertThrows<OfferException> {
            ReleaseOfferReader.read(Forges.GITHUB, """{"tag_name":"latest","html_url":"h","assets":[]}""")
        }
    }

    @Test
    fun `the forges are the public repository's`() {
        assertEquals("https://api.github.com/repos/Ran-n/renar-admin/releases/latest", Forges.GITHUB.latestUrl)
        assertEquals(
            "https://gitlab.com/api/v4/projects/Ran-n%2Frenar-admin/releases/permalink/latest",
            Forges.GITLAB.latestUrl,
        )
    }

    private companion object {
        const val TOO_MANY = 429
    }
}
