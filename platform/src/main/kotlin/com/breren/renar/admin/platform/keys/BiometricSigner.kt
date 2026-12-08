/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.426247
+ Revised: 	2026/12/08 21:38:53.163457
*/

/*
 * Shows the system's unlock prompt (fingerprint, face, or on Android 11 and
 * up the phone's screen lock) bound to one signature operation, and signs
 * once the person unlocks. The prompt needs the activity on screen, which
 * the app keeps in ActivityHolder. Used by KeystoreDeviceKeys.
 */
package com.breren.renar.admin.platform.keys

import android.os.Build
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.biometric.BiometricManager.Authenticators
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.session.KeyException
import com.breren.renar.admin.model.session.KeyProblem
import com.breren.renar.admin.platform.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.Signature
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The activity on screen, set by the app's activity while it lives. */
class ActivityHolder {
    @Volatile
    var current: FragmentActivity? = null

    /** The activity while it is in front (resumed), for screens that must be seen. */
    val front = ResumedGate<FragmentActivity>()
}

/** Signs with a key that needs an unlock, after the system prompt succeeds. */
class BiometricSigner(
    private val host: ActivityHolder,
    private val log: Logger,
) {
    /** Unlocks [signature] (already initialised for signing) with the prompt, then signs [message]. */
    suspend fun sign(
        signature: Signature,
        message: ByteArray,
    ): ByteArray =
        withContext(Dispatchers.Main) {
            val activity = host.current ?: throw KeyException(KeyProblem.FAILED, IllegalStateException("no activity"))
            val unlocked = authenticate(activity, signature)
            try {
                unlocked.update(message)
                unlocked.sign()
            } catch (error: KeyPermanentlyInvalidatedException) {
                log.warn("key_invalidated_while_signing")
                throw KeyException(KeyProblem.INVALIDATED, error)
            } catch (error: GeneralSecurityException) {
                log.error("signing_failed", error)
                throw KeyException(KeyProblem.FAILED, error)
            }
        }

    private suspend fun authenticate(
        activity: FragmentActivity,
        signature: Signature,
    ): Signature =
        suspendCancellableCoroutine { continuation ->
            val callback =
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        val unlocked = result.cryptoObject?.signature
                        if (unlocked == null) {
                            continuation.resumeWithException(KeyException(KeyProblem.FAILED))
                        } else {
                            log.info("unlocked")
                            continuation.resume(unlocked)
                        }
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence,
                    ) {
                        val problem = PromptErrors.problemOf(errorCode)
                        log.warn("unlock_refused", "code" to errorCode, "problem" to problem)
                        continuation.resumeWithException(KeyException(problem))
                    }

                    override fun onAuthenticationFailed() {
                        log.debug("unlock_attempt_not_recognised")
                    }
                }
            val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback)
            prompt.authenticate(promptInfo(activity), BiometricPrompt.CryptoObject(signature))
            continuation.invokeOnCancellation { prompt.cancelAuthentication() }
        }

    private fun promptInfo(activity: FragmentActivity): BiometricPrompt.PromptInfo {
        val builder =
            BiometricPrompt.PromptInfo
                .Builder()
                .setTitle(activity.getString(R.string.unlock_title))
                .setSubtitle(activity.getString(R.string.unlock_subtitle))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
        } else {
            builder
                .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG)
                .setNegativeButtonText(activity.getString(R.string.unlock_cancel))
        }
        return builder.build()
    }
}

/** The prompt's error codes as key problems. */
object PromptErrors {
    fun problemOf(errorCode: Int): KeyProblem =
        when (errorCode) {
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_CANCELED,
            BiometricPrompt.ERROR_TIMEOUT,
            -> KeyProblem.CANCELLED
            BiometricPrompt.ERROR_LOCKOUT, BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> KeyProblem.LOCKED_OUT
            BiometricPrompt.ERROR_NO_BIOMETRICS,
            BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
            BiometricPrompt.ERROR_HW_NOT_PRESENT,
            -> KeyProblem.NO_SCREEN_LOCK
            BiometricPrompt.ERROR_HW_UNAVAILABLE -> KeyProblem.SENSOR_UNAVAILABLE
            else -> KeyProblem.FAILED
        }
}
