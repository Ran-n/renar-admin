/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.472755
+ Revised: 	2026/12/14 19:44:02.632584
*/

/*
 * The phone's signing keys in the Android Keystore: one P-256 key per paired
 * server, asked for in StrongBox when the phone has it and otherwise in the
 * trusted execution environment (where a phone has neither, Android keeps it
 * in software; the app doesn't refuse such phones),
 * usable only right after the person unlocks with a fingerprint, face or
 * (Android 11 and up) the phone's screen lock, and invalidated by Android
 * when a new fingerprint is enrolled. Signing shows the system's biometric
 * prompt (BiometricSigner.kt). The model's side is session/Ports.kt.
 */
package com.breren.renar.admin.platform.keys

import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.session.DeviceKeys
import com.breren.renar.admin.model.session.KeyException
import com.breren.renar.admin.model.session.KeyProblem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.ProviderException
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Where a key is made: StrongBox, or the phone's trusted execution environment. */
private enum class KeyHardware { STRONGBOX, TRUSTED_ENVIRONMENT }

/** [DeviceKeys] in the Android Keystore. */
class KeystoreDeviceKeys(
    private val packageManager: PackageManager,
    private val signer: BiometricSigner,
    private val log: Logger,
) : DeviceKeys {
    override suspend fun create(alias: String): ByteArray =
        withContext(Dispatchers.Default) {
            val hasStrongBox = packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)
            val publicKey =
                try {
                    generate(alias, if (hasStrongBox) KeyHardware.STRONGBOX else KeyHardware.TRUSTED_ENVIRONMENT)
                } catch (error: StrongBoxUnavailableException) {
                    log.warn("strongbox_unavailable", "error" to error.message)
                    generate(alias, KeyHardware.TRUSTED_ENVIRONMENT)
                }
            log.info("key_created", "strongbox" to hasStrongBox)
            publicKey
        }

    override suspend fun sign(
        alias: String,
        message: ByteArray,
    ): ByteArray {
        val signature = Signature.getInstance(SIGNATURE_ALGORITHM)
        try {
            signature.initSign(privateKey(alias))
        } catch (error: KeyPermanentlyInvalidatedException) {
            log.warn("key_invalidated")
            throw KeyException(KeyProblem.INVALIDATED, error)
        } catch (error: GeneralSecurityException) {
            log.error("key_unusable", error)
            throw KeyException(KeyProblem.FAILED, error)
        }
        return signer.sign(signature, message)
    }

    override fun delete(alias: String) {
        try {
            keyStore().deleteEntry(alias)
        } catch (error: GeneralSecurityException) {
            log.error("key_not_deleted", error)
        } catch (error: IOException) {
            // KeyStore.load declares it; thrown out of a finally, it would hide the failure being cleaned up.
            log.error("key_not_deleted", error)
        }
    }

    private fun privateKey(alias: String): PrivateKey =
        keyStore().getKey(alias, null) as? PrivateKey ?: throw KeyException(KeyProblem.INVALIDATED)

    private fun generate(
        alias: String,
        hardware: KeyHardware,
    ): ByteArray {
        val spec =
            KeyGenParameterSpec
                .Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setAlgorithmParameterSpec(ECGenParameterSpec(CURVE))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setUserAuthenticationRequired(true)
                .setInvalidatedByBiometricEnrollment(true)
                .setIsStrongBoxBacked(hardware == KeyHardware.STRONGBOX)
                .also(::requireUnlockForEachUse)
                .build()
        return try {
            KeyPairGenerator
                .getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
                .apply { initialize(spec) }
                .generateKeyPair()
                .public.encoded
        } catch (error: GeneralSecurityException) {
            creationFailed(error)
        } catch (error: ProviderException) {
            creationFailed(error)
        } catch (error: IllegalStateException) {
            creationFailed(error)
        }
    }

    /**
     * Android refuses a key that needs an unlock on a phone with no screen lock
     * (or, before Android 11, no fingerprint); StrongBox refusing is passed on
     * so the key is made without it; anything else is a failure.
     */
    private fun creationFailed(error: Exception): Nothing {
        if (error is StrongBoxUnavailableException) throw error
        val messages = generateSequence<Throwable>(error) { it.cause }.map { it.message.orEmpty().lowercase() }
        val noLock = messages.any { message -> NO_LOCK_HINTS.any { it in message } }
        if (!noLock) log.error("key_not_created", error)
        throw KeyException(if (noLock) KeyProblem.NO_SCREEN_LOCK else KeyProblem.FAILED, error)
    }

    private fun requireUnlockForEachUse(builder: KeyGenParameterSpec.Builder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(
                0,
                KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL,
            )
        } else {
            requireBiometricForEachUse(builder)
        }
    }

    // Android 9 and 10 have no per-use key bound to the screen lock: -1 means a
    // biometric for every use (the only form those versions offer).
    @Suppress("DEPRECATION")
    private fun requireBiometricForEachUse(builder: KeyGenParameterSpec.Builder) {
        builder.setUserAuthenticationValidityDurationSeconds(-1)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        private const val CURVE = "secp256r1"
        private val NO_LOCK_HINTS = listOf("secure lock screen", "biometric must be enrolled")
    }
}
