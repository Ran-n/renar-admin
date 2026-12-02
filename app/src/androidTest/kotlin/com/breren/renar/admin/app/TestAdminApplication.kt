/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:03.288957
+ Revised: 	2026/12/01 11:18:03.288957
*/

/*
 * The app as the instrumented tests run it: the real container with the
 * parts that need a person or the release key swapped out. The phone's key
 * is a software P-256 key (the emulator has no finger to scan; the real
 * Keystore key is checked on its own in SecurityTest), the updater asks the
 * fake forges on this phone (FakeForges.kt), trusts a test release key and
 * installs into a recorder instead of Android's installer, and the build
 * counts as a release so it looks for updates.
 */
package com.breren.renar.admin.app

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import com.breren.renar.admin.model.session.DeviceKeys
import com.breren.renar.admin.model.session.KeyException
import com.breren.renar.admin.model.session.KeyProblem
import com.breren.renar.admin.model.update.AppInstaller
import com.breren.renar.admin.model.update.ReleaseTarget
import com.breren.renar.admin.model.update.signature.ReleaseKey
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Starts [TestAdminApplication] instead of the real one. */
class AdminTestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        cl: ClassLoader?,
        className: String?,
        context: Context?,
    ): Application = super.newApplication(cl, TestAdminApplication::class.java.name, context)
}

/** [AdminApplication] with test keys and installer. */
class TestAdminApplication : AdminApplication() {
    override fun config(): ContainerConfig =
        ContainerConfig(
            keys = { _, _ -> SoftwareDeviceKeys },
            releaseTarget = ReleaseTarget.ANDROID_UNIVERSAL,
            releaseKeys = listOf(TestRelease.key),
            forges = FakeForges.FORGES,
            installer = { _, _, _ -> RecordingInstaller },
        )
}

/** The test release key: signs what the fake server offers. */
object TestRelease {
    val secret: ByteArray = ByteArray(ReleaseKey.KEY_BYTES) { (it * 7 + 3).toByte() }
    val key: ReleaseKey = ReleaseKey.fromSecret(secret)
}

/** P-256 keys in memory, signing without a prompt; the same algorithm as the Keystore key. */
object SoftwareDeviceKeys : DeviceKeys {
    private val pairs = ConcurrentHashMap<String, KeyPair>()

    /** The public keys made so far, so the logcat check can look for them. */
    val publicKeys: List<ByteArray> get() = pairs.values.map { it.public.encoded }

    override suspend fun create(alias: String): ByteArray {
        val generator = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        val pair = generator.generateKeyPair()
        pairs[alias] = pair
        return pair.public.encoded
    }

    override suspend fun sign(
        alias: String,
        message: ByteArray,
    ): ByteArray {
        val pair = pairs[alias] ?: throw KeyException(KeyProblem.INVALIDATED)
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(message)
            sign()
        }
    }

    override fun delete(alias: String) {
        pairs.remove(alias)
    }
}

/** Keeps a copy of each APK the updater hands over, instead of installing it. */
object RecordingInstaller : AppInstaller {
    val installed = CopyOnWriteArrayList<ByteArray>()

    override suspend fun install(apk: File) {
        installed += apk.readBytes()
    }
}
