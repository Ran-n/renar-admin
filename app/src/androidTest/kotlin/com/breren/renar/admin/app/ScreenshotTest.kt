/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.222165
+ Revised: 	2026/12/14 19:41:09.981342
*/

/*
 * Rendered screens, light and dark, English and Spanish, compared with the
 * reviewed baselines in androidTest/assets/screenshots (made on the
 * 1080x2400, 420 dpi API 34 emulator; docs/development.md, "Screenshots").
 * The real activity can't be captured (FLAG_SECURE blanks it), so each
 * screen is drawn alone in the test activity, with the phone's language and
 * dark setting replaced. A missing baseline fails, and each capture is
 * written to the test outputs (build/outputs/connected_android_test_additional_output)
 * for review. The comparison is in ScreenshotBaselines.kt, the looks in Look.kt.
 */
package com.breren.renar.admin.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.breren.renar.admin.model.about.AboutInfo
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.servers.PairedServer
import com.breren.renar.admin.model.servers.ServerAddress
import com.breren.renar.admin.model.servers.ServerList
import com.breren.renar.admin.model.update.BuildKind
import com.breren.renar.admin.model.update.ReleaseTarget
import com.breren.renar.admin.model.update.UpdateSettings
import com.breren.renar.admin.model.update.UpdateStatus
import com.breren.renar.admin.model.update.UpdateView
import com.breren.renar.admin.model.update.Version
import com.breren.renar.admin.ui.about.AboutScreen
import com.breren.renar.admin.ui.lock.LockedScreen
import com.breren.renar.admin.ui.pairing.CameraBlocked
import com.breren.renar.admin.ui.pairing.CameraFailed
import com.breren.renar.admin.ui.pairing.WelcomeScreen
import com.breren.renar.admin.ui.shared.TestTags
import com.breren.renar.admin.ui.workspace.ServerSwitch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun welcome() = everyLook("welcome") { WelcomeScreen(null, onAbout = {}) {} }

    @Test
    fun pairingRefused() = everyLook("pairing-refused") { WelcomeScreen(Problem.PAIRING_REFUSED, onAbout = {}) {} }

    @Test
    fun cameraFailed() = everyLook("camera-failed") { CameraFailed(Modifier.fillMaxSize()) {} }

    @Test
    fun cameraBlocked() = everyLook("camera-blocked") { CameraBlocked(Modifier.fillMaxSize()) {} }

    @Test
    fun phoneRemoved() = everyLook("phone-removed") { LockedScreen("renar.example", Problem.PHONE_REMOVED, NoActions) }

    @Test
    fun lockedWithServerBar() =
        everyLook("locked-with-bar") {
            val server = PairedServer("1", ServerAddress.parse("https://renar.example/panel")!!, 1, "key-1")
            Column(modifier = Modifier.fillMaxSize()) {
                ServerSwitch(ServerList(listOf(server), server.id), NoActions, lock = null)
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    LockedScreen(server.label, Problem.SERVER_DOWN, NoActions)
                }
            }
        }

    /** About from its top: the title, the build, the links up to Releases on GitHub. */
    @Test
    fun about() = everyLook("about") { AboutLook() }

    /** About scrolled to its end, so the last links (GitLab, Codeberg, Changelog, Issues) are in a baseline too. */
    @Test
    fun aboutBottom() = everyLook("about-bottom", beforeCapture = { swipeToEnd() }) { AboutLook() }

    @Composable
    private fun AboutLook() {
        val build = BuildKind.Release(ReleaseTarget.ANDROID_UNIVERSAL)
        val update = UpdateView(build, Version.parse(VERSION)!!, UpdateStatus.NotChecked, UpdateSettings())
        AboutScreen(AboutInfo(VERSION, BUILD, build), update, NoActions, NoActions)
    }

    /**
     * Draws [screen] in each language and scheme, one after another, and compares each with its baseline.
     * [beforeCapture] runs in each look first (for example a scroll).
     */
    private fun everyLook(
        name: String,
        beforeCapture: () -> Unit = {},
        screen: @Composable () -> Unit,
    ) {
        var look by mutableStateOf(LOOKS.first())
        compose.setContent { InLook(look, screen) }
        val failures =
            LOOKS.mapNotNull { next ->
                look = next
                compose.waitForIdle()
                beforeCapture()
                val file = "$name-${next.language}-${if (next.dark) "dark" else "light"}.png"
                checkBaseline(file, compose.onRoot().captureToImage().asAndroidBitmap())
            }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** Swipes the scroll container up until it stops; each swipe is clamped at the end, so extras are harmless. */
    private fun swipeToEnd() {
        repeat(SWIPES_TO_END) {
            compose.onNodeWithTag(TestTags.ABOUT).performTouchInput { swipeUp() }
            compose.waitForIdle()
        }
    }

    private companion object {
        const val VERSION = "1.0.0"
        const val BUILD = 10_000L
        const val SWIPES_TO_END = 6
    }
}
