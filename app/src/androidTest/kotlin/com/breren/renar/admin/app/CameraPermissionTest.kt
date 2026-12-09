/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 17:23:40.056296
+ Revised: 	2026/12/09 08:26:07.412226
*/

/*
 * A camera refused for good: Android answers the request at once without
 * asking (the permission is marked user-fixed through pm, as a second
 * refusal leaves it), and the app offers its settings page instead of an
 * Allow button that can no longer do anything.
 */
package com.breren.renar.admin.app

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraPermissionTest {
    private val compose = createEmptyComposeRule()
    private val harness = AppHarness { compose.waitForIdle() }

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(compose).around(harness)

    @After
    fun allowAskingAgain() {
        shell("pm clear-permission-flags ${harness.app.packageName} $CAMERA $FLAGS")
    }

    @Test
    fun aCameraRefusedForGoodOffersTheAppSettings() {
        shell("pm set-permission-flags ${harness.app.packageName} $CAMERA $FLAGS")
        AppHarness.onMain { harness.container.access.scan() }

        compose.onNodeWithText("Allow the camera").performClick()
        // Android's request can pause the app while its dialog is up, and there is no compose tree then: wait on the
        // app's own state, and look at the screen once the app is back in front.
        harness.waitForCamera("the camera to be refused for good", CameraAccess.BLOCKED)
        compose.onNodeWithText("The camera is turned off", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Open settings").assertIsDisplayed()

        compose.onNodeWithText("Open settings").performClick()
        harness.waitFor("the app's settings page") { shell("dumpsys activity activities").contains(SETTINGS_PAGE) }
    }

    private fun shell(command: String): String =
        ParcelFileDescriptor
            .AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command),
            ).bufferedReader()
            .use { it.readText() }

    private companion object {
        const val CAMERA = "android.permission.CAMERA"
        const val FLAGS = "user-set user-fixed"
        const val SETTINGS_PAGE = "InstalledAppDetails"
    }
}
