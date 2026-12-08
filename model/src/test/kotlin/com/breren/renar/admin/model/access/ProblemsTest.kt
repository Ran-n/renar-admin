/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:07.739476
+ Revised: 	2026/12/08 17:32:41.098725
*/

/*
 * Each failure maps to its own problem and remedy.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.session.ApiFailure
import com.breren.renar.admin.model.session.KeyProblem
import com.breren.renar.admin.model.session.NetworkFailure
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ProblemsTest {
    @Test
    fun `a refusal while pairing means the code is no good`() {
        assertEquals(Problem.PAIRING_REFUSED, Problems.of(ApiFailure.Refused, Step.PAIRING))
        assertEquals(Remedy.SCAN_AGAIN, Problem.PAIRING_REFUSED.remedy)
    }

    @Test
    fun `a refusal while signing in means the phone was removed`() {
        assertEquals(Problem.PHONE_REMOVED, Problems.of(ApiFailure.Refused, Step.SIGNING_IN))
        assertEquals(Remedy.PAIR_AGAIN, Problem.PHONE_REMOVED.remedy)
    }

    @Test
    fun `network failures each have their own problem, all retryable`() {
        val problems = NetworkFailure.entries.map { Problems.of(ApiFailure.Network(it), Step.SIGNING_IN) }

        assertEquals(listOf(Problem.NO_NETWORK, Problem.SERVER_DOWN, Problem.CERTIFICATE), problems)
        problems.forEach { assertEquals(Remedy.RETRY, it.remedy) }
    }

    @Test
    fun `a 422 is the app's own bug and other answers mean the server is in trouble`() {
        assertEquals(Problem.APP_FAILURE, Problems.of(ApiFailure.AppBug(422), Step.PAIRING))
        assertEquals(Problem.SERVER_DOWN, Problems.of(ApiFailure.UnexpectedAnswer(502), Step.SIGNING_IN))
    }

    @Test
    fun `key problems`() {
        assertEquals(
            listOf(
                Problem.KEY_INVALIDATED,
                Problem.CANCELLED,
                Problem.LOCKED_OUT,
                Problem.NO_SCREEN_LOCK,
                Problem.SENSOR_UNAVAILABLE,
                Problem.APP_FAILURE,
            ),
            KeyProblem.entries.map(Problems::of),
        )
        assertEquals(Remedy.PAIR_AGAIN, Problem.KEY_INVALIDATED.remedy)
    }
}
