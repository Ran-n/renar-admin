/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/08 17:32:40.669835
+ Revised: 	2026/12/08 17:32:40.669835
*/

/*
 * Each fingerprint prompt error becomes the problem whose message and remedy
 * fit it: a busy sensor is temporary (try again), never "set up a screen lock".
 */
package com.breren.renar.admin.platform.keys

import androidx.biometric.BiometricPrompt
import com.breren.renar.admin.model.session.KeyProblem
import org.junit.Assert.assertEquals
import org.junit.Test

class PromptErrorsTest {
    @Test
    fun `closing or timing out the prompt is a cancel`() {
        listOf(
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON,
            BiometricPrompt.ERROR_CANCELED,
            BiometricPrompt.ERROR_TIMEOUT,
        ).forEach { assertEquals(KeyProblem.CANCELLED, PromptErrors.problemOf(it)) }
    }

    @Test
    fun `a busy sensor is temporary, not a missing screen lock`() {
        assertEquals(KeyProblem.SENSOR_UNAVAILABLE, PromptErrors.problemOf(BiometricPrompt.ERROR_HW_UNAVAILABLE))
    }

    @Test
    fun `nothing set up to unlock with asks for a screen lock`() {
        listOf(
            BiometricPrompt.ERROR_NO_BIOMETRICS,
            BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
            BiometricPrompt.ERROR_HW_NOT_PRESENT,
        ).forEach { assertEquals(KeyProblem.NO_SCREEN_LOCK, PromptErrors.problemOf(it)) }
    }

    @Test
    fun `too many tries is a lockout and anything else a failure`() {
        assertEquals(KeyProblem.LOCKED_OUT, PromptErrors.problemOf(BiometricPrompt.ERROR_LOCKOUT))
        assertEquals(KeyProblem.LOCKED_OUT, PromptErrors.problemOf(BiometricPrompt.ERROR_LOCKOUT_PERMANENT))
        assertEquals(KeyProblem.FAILED, PromptErrors.problemOf(BiometricPrompt.ERROR_VENDOR))
    }
}
