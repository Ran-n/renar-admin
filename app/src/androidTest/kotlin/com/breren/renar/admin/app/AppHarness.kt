/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:02.972627
+ Revised: 	2026/12/09 08:26:07.451568
*/

/*
 * What the instrumented flows share: the fake panel, the app launched on its
 * real activity, the model's state, waiting for a condition, and running on
 * the main thread. Each test runs in a fresh process with no saved servers
 * (Test Orchestrator, clearPackageData).
 */
package com.breren.renar.admin.app

import android.os.SystemClock
import android.webkit.CookieManager
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.breren.renar.admin.model.access.AccessState
import org.junit.rules.ExternalResource
import java.util.concurrent.atomic.AtomicReference

/**
 * The fake panel and the app, for one test. With a Compose test rule, [settle] lets it
 * recompose while waiting (the rule holds the app's frames until the test syncs).
 */
class AppHarness(
    private val settle: () -> Unit = {},
) : ExternalResource() {
    lateinit var panel: FakePanel
    lateinit var scenario: ActivityScenario<MainActivity>

    val app: TestAdminApplication get() = ApplicationProvider.getApplicationContext()
    val container: AdminContainer get() = app.container
    val state: AccessState get() = container.access.view.value.state

    override fun before() {
        panel = FakePanel().start()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    override fun after() {
        scenario.close()
        panel.stop()
    }

    /** Scans the panel's pairing code and waits for the panel to open, signed in. */
    fun pairAndOpen() {
        onMain { container.access.scanned(panel.invite()) }
        waitFor("the panel open") { (state as? AccessState.Open)?.let { it.problem == null } ?: false }
        waitFor("the home page served") { panel.pagesServed.isNotEmpty() }
        waitFor("the home page shown") { container.access.lastPageUrl != null }
    }

    /** Opens [url] in the panel's web view, as following a link would. */
    fun browse(url: String) {
        scenario.onActivity { it.webViews.current!!.loadUrl(url) }
    }

    /** Taps the link with [id] on the panel page, as a person would. */
    fun click(id: String) {
        scenario.onActivity { it.webViews.current!!.evaluateJavascript("document.getElementById('$id').click()", null) }
    }

    /** The Back button. */
    fun pressBack() {
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    }

    /** Runs [script] in the panel's page and returns its answer as JSON text (`"null"` for none). */
    fun runScript(script: String): String {
        val answer = AtomicReference<String?>(null)
        scenario.onActivity { activity -> activity.webViews.current!!.evaluateJavascript(script) { answer.set(it) } }
        waitFor("the page's answer") { answer.get() != null }
        return answer.get()!!
    }

    /** The web view's current address. */
    fun webViewUrl(): String? {
        var url: String? = null
        scenario.onActivity { url = it.webViews.current?.url }
        return url
    }

    /** The session cookie the web view holds for the panel, if any. */
    fun sessionCookie(): String? {
        var cookies: String? = null
        onMain { cookies = CookieManager.getInstance().getCookie(panel.base + "/") }
        return cookies
    }

    /**
     * Waits until the app's camera permission is [access]. Polled from the test thread, without the compose
     * rule: while Android's permission request is up the app is paused and has no compose tree to query.
     */
    fun waitForCamera(
        what: String,
        access: CameraAccess,
    ) {
        val end = SystemClock.uptimeMillis() + TIMEOUT
        var seen: CameraAccess? = null
        while (SystemClock.uptimeMillis() < end) {
            scenario.onActivity { seen = it.camera.state.value }
            if (seen == access) return
            SystemClock.sleep(POLL)
        }
        throw AssertionError("timed out waiting for $what; the camera is $seen")
    }

    fun waitFor(
        what: String,
        timeoutMillis: Long = TIMEOUT,
        condition: () -> Boolean,
    ) {
        val end = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < end) {
            settle()
            var met = false
            onMain { met = condition() }
            if (met) return
            SystemClock.sleep(POLL)
        }
        throw AssertionError("timed out waiting for $what; the app is at $state")
    }

    companion object {
        private const val TIMEOUT = 15_000L
        private const val POLL = 100L

        fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)
    }
}
