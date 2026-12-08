/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.222165
+ Revised: 	2026/12/08 17:26:37.361703
*/

/*
 * Rendered screens, light and dark, English and Spanish, compared with the
 * reviewed baselines in androidTest/assets/screenshots (made on the
 * 1080x2400, 420 dpi API 34 emulator; docs/development.md, "Screenshots").
 * The real activity can't be captured (FLAG_SECURE blanks it), so each
 * screen is drawn alone in the test activity, with the phone's language and
 * dark setting replaced. A missing baseline fails, and each capture is
 * written to the test outputs (build/outputs/connected_android_test_additional_output)
 * for review.
 */
package com.breren.renar.admin.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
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
import com.breren.renar.admin.ui.shared.AdminTheme
import com.breren.renar.admin.ui.workspace.ServerSwitch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileNotFoundException
import java.util.Locale
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun welcome() = everyLook("welcome") { WelcomeScreen(null) {} }

    @Test
    fun pairingRefused() = everyLook("pairing-refused") { WelcomeScreen(Problem.PAIRING_REFUSED) {} }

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

    @Test
    fun about() =
        everyLook("about") {
            val build = BuildKind.Release(ReleaseTarget.ANDROID_UNIVERSAL)
            val update = UpdateView(build, Version.parse(VERSION)!!, UpdateStatus.NotChecked, UpdateSettings())
            AboutScreen(AboutInfo(VERSION, BUILD, build), update, NoActions, NoActions)
        }

    /** Draws [screen] in each language and scheme, one after another, and compares each with its baseline. */
    private fun everyLook(
        name: String,
        screen: @Composable () -> Unit,
    ) {
        var look by mutableStateOf(LOOKS.first())
        compose.setContent { InLook(look, screen) }
        val failures =
            LOOKS.mapNotNull { next ->
                look = next
                compose.waitForIdle()
                val file = "$name-${next.language}-${if (next.dark) "dark" else "light"}.png"
                check(file, compose.onRoot().captureToImage().asAndroidBitmap())
            }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    /** Null when [shot] matches the baseline [file]; else why not. Writes [shot] to the test outputs. */
    private fun check(
        file: String,
        shot: Bitmap,
    ): String? {
        TestStorage().openOutputFile("screenshots/$file").use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val baseline = baseline(file)
        val sameSize = baseline?.takeIf { it.width == shot.width && it.height == shot.height }
        val differing = sameSize?.let { differingPixels(it, shot) }
        return when {
            baseline == null -> "$file: no baseline (review the capture in the test outputs and add it)"
            differing == null -> "$file: ${shot.width}x${shot.height}, baseline ${baseline.width}x${baseline.height}"
            differing <= shot.width * shot.height * MAX_DIFFERING -> null
            else -> "$file: $differing pixels differ"
        }
    }

    private fun baseline(file: String): Bitmap? =
        try {
            InstrumentationRegistry.getInstrumentation().context.assets.open("screenshots/$file").use {
                BitmapFactory.decodeStream(it)
            }
        } catch (_: FileNotFoundException) {
            null
        }

    private fun differingPixels(
        a: Bitmap,
        b: Bitmap,
    ): Int {
        val first = IntArray(a.width * a.height).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
        val second = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return first.indices.count { channelsDiffer(first[it], second[it]) }
    }

    private fun channelsDiffer(
        a: Int,
        b: Int,
    ): Boolean = CHANNEL_SHIFTS.any { shift -> abs((a shr shift and BYTE) - (b shr shift and BYTE)) > TOLERANCE }

    private companion object {
        const val VERSION = "1.0.0"
        const val BUILD = 10_000L
        const val MAX_DIFFERING = 0.002
        const val TOLERANCE = 24
        const val BYTE = 0xFF
        val CHANNEL_SHIFTS = listOf(0, 8, 16, 24)
        val LOOKS = listOf(Look("en", false), Look("en", true), Look("es", false), Look("es", true))
    }
}

/** A language and a light or dark scheme. */
data class Look(
    val language: String,
    val dark: Boolean,
)

/** [content] as the phone would draw it in [look]. */
@Composable
private fun InLook(
    look: Look,
    content: @Composable () -> Unit,
) {
    val base = LocalContext.current
    val configuration =
        Configuration(LocalConfiguration.current).apply {
            setLocale(Locale.forLanguageTag(look.language))
            val night = if (look.dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        }
    val context = base.createConfigurationContext(configuration)
    CompositionLocalProvider(
        LocalContext provides context,
        LocalConfiguration provides configuration,
        LocalResources provides context.resources,
    ) {
        AdminTheme(dark = look.dark) {
            // The app draws every screen on this (AdminScreen); drawn alone, they need it too.
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) { content() }
        }
    }
}
