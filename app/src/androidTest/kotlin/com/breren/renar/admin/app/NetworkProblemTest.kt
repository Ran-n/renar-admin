/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.113178
+ Revised: 	2026/12/09 08:35:48.210238
*/

/*
 * Each network problem gets its own message with Try again: a server whose
 * certificate the phone doesn't trust (a real HTTPS server with a
 * self-signed certificate; the app never lets it through), a server that
 * isn't there (also once locked: its server bar can still forget it), a
 * panel page that stops loading and a page engine that crashes.
 */
package com.breren.renar.admin.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.breren.renar.admin.model.access.AccessState
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.ui.shared.TestTags
import okhttp3.mockwebserver.MockWebServer
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NetworkProblemTest {
    private val compose = createEmptyComposeRule()
    private val harness = AppHarness { compose.waitForIdle() }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(compose).around(harness)

    @Test
    fun anUntrustedCertificateIsRefusedAndCantBeSkipped() {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val https = MockWebServer()
        https.useHttps(
            HandshakeCertificates
                .Builder()
                .heldCertificate(certificate)
                .build()
                .sslSocketFactory(),
            false,
        )
        https.start()
        try {
            val invite = """{"v":1,"server":"${https.url("/admin-test").toString().trimEnd('/')}","code":"c"}"""
            AppHarness.onMain { harness.container.access.scanned(invite) }

            harness.waitFor("the certificate problem") { harness.state == AccessState.Welcome(Problem.CERTIFICATE) }
            compose.onNodeWithText("This can't be skipped", substring = true).assertIsDisplayed()
            // before pairing the welcome screen's only action is scanning again (see aServerThatIsntThereSaysSo)
            compose.onNodeWithTag(TestTags.REMEDY).assertTextEquals("Scan again")
            assertEquals("the app never sent a request past the handshake", 0, https.requestCount)
        } finally {
            https.shutdown()
        }
    }

    @Test
    fun aServerThatIsntThereSaysSo() {
        val invite = harness.panel.invite()
        harness.panel.stop()

        AppHarness.onMain { harness.container.access.scanned(invite) }

        harness.waitFor("the server problem") { harness.state == AccessState.Welcome(Problem.SERVER_DOWN) }
        compose.onNodeWithTag(TestTags.PROBLEM).assertIsDisplayed()
        compose.onNodeWithText("The panel can't be reached right now. Try again in a moment.").assertIsDisplayed()
        // before pairing the only retry is scanning again, so the button says so (it used to say Try again)
        compose.onNodeWithTag(TestTags.REMEDY).assertTextEquals("Scan again")
    }

    @Test
    fun aLockedServerThatIsntThereCanStillBeForgotten() {
        harness.pairAndOpen()
        AppHarness.onMain { harness.container.access.lock() }
        harness.waitFor("the lock") { harness.state is AccessState.Locked }
        harness.panel.stop()
        AppHarness.onMain { harness.container.access.unlock() }
        harness.waitFor("the server problem") { harness.state == AccessState.Locked(Problem.SERVER_DOWN) }

        compose.onNodeWithTag(TestTags.SERVER_MENU).performClick()
        compose.onNodeWithText("Lock now").assertDoesNotExist()
        compose.onNodeWithText("Forget", substring = true).performClick()

        harness.waitFor("the welcome screen") { harness.state == AccessState.Welcome() }
        assertEquals(0, harness.container.access.view.value.servers.servers.size)
    }

    @Test
    fun aPageThatStopsLoadingShowsTheProblemOverThePanel() {
        harness.pairAndOpen()
        harness.panel.stop()

        harness.click("users")

        harness.waitFor("the page problem") { (harness.state as? AccessState.Open)?.problem == Problem.SERVER_DOWN }
        compose.onNodeWithText("Try again").assertIsDisplayed()
    }

    @Test
    fun aRendererThatDiesShowsAProblemAndTryAgainOpensTheSamePage() {
        harness.pairAndOpen()
        val served = harness.panel.pagesServed.size

        harness.browse("chrome://crash") // kills the web view's renderer

        harness.waitFor("the renderer problem") { (harness.state as? AccessState.Open)?.problem == Problem.APP_FAILURE }
        compose.onNodeWithText("Try again").performClick()
        harness.waitFor("the page served again") { harness.panel.pagesServed.size > served }
        harness.waitFor("the problem cleared") { (harness.state as? AccessState.Open)?.problem == null }
        // the lock clears the cookies and the cache through a new cache view: the dead one was dropped
        AppHarness.onMain { harness.container.access.lock() }
        harness.waitFor("the lock after the crash") { harness.state is AccessState.Locked }
    }
}
