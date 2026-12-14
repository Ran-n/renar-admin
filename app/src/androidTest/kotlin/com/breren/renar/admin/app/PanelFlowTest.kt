/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.191674
+ Revised: 	2026/12/14 20:04:45.756889
*/

/*
 * The app's flows on the emulator, against the fake panel (FakePanel.kt):
 * pairing and sign-in, a refused code, lock and unlock back to the same
 * page, a removed phone, an expired session, rotation, the Back button and
 * links to elsewhere.
 */
package com.breren.renar.admin.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.breren.renar.admin.model.access.AccessState
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.ui.shared.TestTags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PanelFlowTest {
    private val compose = createEmptyComposeRule()
    private val harness = AppHarness { compose.waitForIdle() }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(compose).around(harness)

    @Test
    fun firstStartAsksToScanThePanelsCode() {
        compose.onNodeWithTag(TestTags.WELCOME).assertIsDisplayed()
        compose.onNodeWithText("Scan the code from the panel's Phones page.").assertIsDisplayed()
    }

    @Test
    fun beforeAnyPairingAboutIsReachableFromWelcome() {
        compose.onNodeWithTag(TestTags.WELCOME_ABOUT).performClick()
        compose.onNodeWithTag(TestTags.ABOUT).assertIsDisplayed()
        harness.pressBack()
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.ABOUT).assertDoesNotExist()
        compose.onNodeWithTag(TestTags.WELCOME).assertIsDisplayed()
    }

    @Test
    fun pairingOpensThePanelSignedIn() {
        harness.pairAndOpen()

        val (path, cookie) = harness.panel.pagesServed.first()
        assertEquals(FakePanel.ADMIN_PATH + "/", path)
        assertTrue(cookie.startsWith("session-"))
        assertEquals(1, harness.panel.sessionsOpened.get())
        compose.onNodeWithTag(TestTags.SERVER_SWITCH).assertIsDisplayed()
    }

    @Test
    fun aRefusedCodeSaysWhyAndOffersToScanAgain() {
        AppHarness.onMain { harness.container.access.scanned(harness.panel.invite("expired")) }

        harness.waitFor("the refusal") { harness.state == AccessState.Welcome(Problem.PAIRING_REFUSED) }
        compose.onNodeWithTag(TestTags.PROBLEM).assertIsDisplayed()
        compose.onNodeWithText("Scan again").assertIsDisplayed()
    }

    // The process lives on after Close; opening again must still sign in anew, however soon.
    @Test
    fun closingAndReopeningSoonSignsInAgain() {
        harness.pairAndOpen()
        val before = harness.panel.sessionsOpened.get()

        harness.pressBack()
        compose.onNodeWithText("Close").performClick()
        harness.waitFor("the lock") { harness.state is AccessState.Locked }
        harness.scenario.close()
        harness.scenario = ActivityScenario.launch(MainActivity::class.java)

        harness.waitFor("a new sign-in") { harness.panel.sessionsOpened.get() == before + 1 }
    }

    @Test
    fun lockingEndsTheSessionAndUnlockingReturnsToTheSamePage() {
        harness.pairAndOpen()
        harness.click("users")
        harness.waitFor("the users page") {
            harness.container.access.lastPageUrl
                .orEmpty()
                .endsWith("/users")
        }

        AppHarness.onMain { harness.container.access.lock() }
        harness.waitFor("the lock") { harness.state is AccessState.Locked }
        assertFalse(harness.sessionCookie().orEmpty().contains("renar_admin="))
        compose.onNodeWithTag(TestTags.UNLOCK).performClick()

        harness.waitFor("the users page again") {
            harness.panel.pagesServed.count { it.first.endsWith("/users") } == 2
        }
        val (first, second) = harness.panel.pagesServed.filter { it.first.endsWith("/users") }
        assertNotEquals(first.second, second.second)
    }

    @Test
    fun aLockLeavesNothingOfThePagesWebStorage() {
        harness.pairAndOpen()
        harness.runScript("localStorage.setItem('left', 'behind'); 'set'")

        AppHarness.onMain { harness.container.access.lock() }
        harness.waitFor("the lock") { harness.state is AccessState.Locked }
        AppHarness.onMain { harness.container.access.unlock() }
        harness.waitFor("the panel again") { harness.state is AccessState.Open }
        harness.waitFor("a page shown") { harness.webViewUrl() != null }

        assertEquals("null", harness.runScript("localStorage.getItem('left')"))
    }

    @Test
    fun aRemovedPhoneIsToldToPairAgain() {
        harness.pairAndOpen()
        harness.panel.phoneRemoved = true

        AppHarness.onMain { harness.container.access.lock() }
        harness.waitFor("the lock") { harness.state is AccessState.Locked }
        AppHarness.onMain { harness.container.access.unlock() }

        harness.waitFor("the removal") { harness.state == AccessState.Locked(Problem.PHONE_REMOVED) }
        compose.onNodeWithText("This phone was removed. Pair it again.").assertIsDisplayed()
    }

    @Test
    fun anExpiredSessionSignsInAgainAndReturnsToThePage() {
        harness.pairAndOpen()
        harness.panel.expireSessions()

        harness.click("settings")

        harness.waitFor("the settings page with a new session") {
            harness.panel.pagesServed.any { it.first.endsWith("/settings") }
        }
        assertEquals(2, harness.panel.sessionsOpened.get())
        harness.waitFor("the web view on settings") { harness.webViewUrl().orEmpty().endsWith("/settings") }
    }

    @Test
    fun rotatingKeepsThePageAndTheSession() {
        harness.pairAndOpen()
        harness.browse(harness.panel.page("users"))
        harness.waitFor("the users page") {
            harness.container.access.lastPageUrl
                .orEmpty()
                .endsWith("/users")
        }

        harness.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        harness.scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()

        assertTrue(harness.state is AccessState.Open)
        harness.waitFor("the users page kept") { harness.webViewUrl().orEmpty().endsWith("/users") }
        assertEquals(1, harness.panel.sessionsOpened.get())
    }

    @Test
    fun aboutAndBackKeepThePageWithoutLoadingItAgain() {
        harness.pairAndOpen()
        harness.click("users")
        harness.waitFor("the users page") { harness.webViewUrl().orEmpty().endsWith("/users") }
        val served = harness.panel.pagesServed.size

        compose.onNodeWithTag(TestTags.SERVER_MENU).performClick()
        compose.onNodeWithText("About renar admin").performClick()
        compose.onNodeWithTag(TestTags.ABOUT).assertIsDisplayed()
        harness.pressBack()
        compose.waitForIdle()

        compose.onNodeWithTag(TestTags.PANEL).assertIsDisplayed()
        assertTrue(harness.webViewUrl().orEmpty().endsWith("/users"))
        assertEquals(served, harness.panel.pagesServed.size)
    }

    @Test
    fun backGoesToThePreviousPageThenAsksBeforeClosing() {
        harness.pairAndOpen()
        harness.browse(harness.panel.page("users"))
        harness.waitFor("the users page") {
            harness.container.access.lastPageUrl
                .orEmpty()
                .endsWith("/users")
        }

        harness.pressBack()
        harness.waitFor("the home page") { harness.webViewUrl().orEmpty().endsWith(FakePanel.ADMIN_PATH + "/") }
        harness.pressBack()

        compose.onNodeWithTag(TestTags.CLOSE_DIALOG).assertIsDisplayed()
        compose.onNodeWithText("Stay").performClick()
        compose.onNodeWithTag(TestTags.CLOSE_DIALOG).assertDoesNotExist()
        harness.scenario.onActivity { assertFalse(it.isFinishing) }
    }

    @Test
    fun linksToElsewhereOpenInTheBrowser() {
        val filter =
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("https")
            }
        val result = Instrumentation.ActivityResult(Activity.RESULT_OK, null)
        val browser = InstrumentationRegistry.getInstrumentation().addMonitor(filter, result, true)
        harness.pairAndOpen()

        harness.click("outside")

        harness.waitFor("the browser asked") { browser.hits == 1 }
        assertTrue(harness.webViewUrl().orEmpty().startsWith(harness.panel.base))
        InstrumentationRegistry.getInstrumentation().removeMonitor(browser)
    }

    // A form POST never reaches shouldOverrideUrlLoading: onPageStarted must stop it and open the browser.
    @Test
    fun aFormPostingElsewhereOpensTheBrowserNotTheApp() {
        val filter =
            IntentFilter(Intent.ACTION_VIEW).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataScheme("https")
            }
        val result = Instrumentation.ActivityResult(Activity.RESULT_OK, null)
        val browser = InstrumentationRegistry.getInstrumentation().addMonitor(filter, result, true)
        harness.pairAndOpen()

        harness.runScript("document.getElementById('post-outside').submit(); 'sent'")

        harness.waitFor("the browser asked") { browser.hits == 1 }
        InstrumentationRegistry.getInstrumentation().removeMonitor(browser)
    }
}
