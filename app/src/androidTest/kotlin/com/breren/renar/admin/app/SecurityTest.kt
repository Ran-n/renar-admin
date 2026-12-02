/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.257868
+ Revised: 	2026/12/01 11:18:03.257868
*/

/*
 * Security checks on the installed app: the window is kept out of
 * screenshots, only the main screen is exported, nothing is backed up, no
 * cleartext except to this computer in debug builds, no secret of a whole
 * pairing and sign-in reaches logcat, and the real Keystore key has the
 * protections the app asks for.
 */
package com.breren.renar.admin.app

import android.app.KeyguardManager
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.security.NetworkSecurityPolicy
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.breren.renar.admin.model.session.PanelContract
import com.breren.renar.admin.platform.keys.BiometricSigner
import com.breren.renar.admin.platform.keys.KeystoreDeviceKeys
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyFactory
import java.security.KeyStore
import java.security.PrivateKey

@RunWith(AndroidJUnit4::class)
class SecurityTest {
    @get:Rule
    val harness = AppHarness()

    @Test
    fun theWindowIsKeptOutOfScreenshots() {
        harness.scenario.onActivity {
            assertTrue(it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
        }
    }

    @Test
    fun onlyTheMainScreenIsExportedAndNothingIsBackedUp() {
        val info = packageInfo()
        val activities = info.activities.orEmpty().filter { it.exported && it.name != DEBUG_TEST_ACTIVITY }
        val receivers = info.receivers.orEmpty().filter { it.exported && it.permission !in SYSTEM_ONLY }
        val others = info.services.orEmpty().filter { it.exported } + info.providers.orEmpty().filter { it.exported }
        assertEquals(listOf(MainActivity::class.java.name), activities.map { it.name })
        assertEquals(emptyList<String>(), (receivers + others).map { it.name })
        assertEquals(0, info.applicationInfo!!.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
    }

    @Test
    fun cleartextOnlyToThisComputerInDebugBuilds() {
        val policy = NetworkSecurityPolicy.getInstance()
        assertFalse(policy.isCleartextTrafficPermitted("panel.example.org"))
        assertFalse(policy.isCleartextTrafficPermitted("example.org"))
        assertEquals(BuildConfig.DEBUG, policy.isCleartextTrafficPermitted("10.0.2.2"))
    }

    @Test
    fun noSecretOfAPairingAndSignInReachesLogcat() {
        harness.pairAndOpen()
        harness.click("users")
        harness.waitFor("the users page") { harness.panel.pagesServed.any { it.first.endsWith("/users") } }

        val log = ownLogcat()
        assertTrue("the app logged its flow", log.contains("renar-admin"))
        val secrets =
            harness.panel.secrets + SoftwareDeviceKeys.publicKeys.map(PanelContract::base64Url) +
                harness.panel.pagesServed.map { it.second }
        secrets.forEach { assertFalse("a secret reached logcat", log.contains(it)) }
    }

    @Test
    fun theRealKeystoreKeyNeedsAnUnlockAndDiesWithANewFingerprint() {
        val context = harness.app
        assumeTrue(
            "the emulator needs a screen lock (adb shell locksettings set-pin 1111)",
            context.getSystemService(KeyguardManager::class.java).isDeviceSecure,
        )
        val log = harness.container.log.child("test")
        val keys = KeystoreDeviceKeys(context.packageManager, BiometricSigner(harness.container.activities, log), log)
        val alias = "security-test"
        try {
            val publicKey = runBlocking { keys.create(alias) }
            assertTrue(publicKey.isNotEmpty())
            val private = KeyStore.getInstance(KEYSTORE).apply { load(null) }.getKey(alias, null) as PrivateKey
            val info = KeyFactory.getInstance(private.algorithm, KEYSTORE).getKeySpec(private, KeyInfo::class.java)
            assertTrue(info.isUserAuthenticationRequired)
            // Android binds the key to the enrolled fingerprints only when there are some; the
            // emulator has none, so this part is the owner's check on a real phone (TODO.md).
            if (hasStrongBiometric()) assertTrue(info.isInvalidatedByBiometricEnrollment)
            assertEquals(KeyProperties.PURPOSE_SIGN, info.purposes)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                assertEquals(0, info.userAuthenticationValidityDurationSeconds)
                assertEquals(
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
                    info.userAuthenticationType,
                )
            }
        } finally {
            keys.delete(alias)
        }
    }

    private fun hasStrongBiometric(): Boolean =
        BiometricManager.from(harness.app).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS

    private fun packageInfo() =
        harness.app.packageManager.getPackageInfo(
            harness.app.packageName,
            PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or
                PackageManager.GET_PROVIDERS,
        )

    private fun ownLogcat(): String {
        val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "--pid=${Process.myPid()}"))
        return process.inputStream
            .bufferedReader()
            .use { it.readText() }
            .also { process.waitFor() }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"

        // compose ui-test-manifest's empty activity, in debug builds only.
        const val DEBUG_TEST_ACTIVITY = "androidx.activity.ComponentActivity"

        // Receivers only the system may send to (the profile installer's, guarded by DUMP).
        val SYSTEM_ONLY = setOf("android.permission.DUMP")
    }
}
