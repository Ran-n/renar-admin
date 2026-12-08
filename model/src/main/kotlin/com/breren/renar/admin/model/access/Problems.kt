/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:06.694806
+ Revised: 	2026/12/08 17:39:50.071302
*/

/*
 * Which [Problem] a failure means. A refusal means different things while
 * pairing (the code is used or expired) and while signing in (the phone was
 * removed), so the caller says which it was doing.
 */
package com.breren.renar.admin.model.access

import com.breren.renar.admin.model.session.ApiFailure
import com.breren.renar.admin.model.session.KeyProblem
import com.breren.renar.admin.model.session.NetworkFailure

/** What the app was doing when a call failed. */
enum class Step { PAIRING, SIGNING_IN }

/** Failure to [Problem]. */
object Problems {
    fun of(
        failure: ApiFailure,
        step: Step,
    ): Problem =
        when (failure) {
            ApiFailure.Refused -> if (step == Step.PAIRING) Problem.PAIRING_REFUSED else Problem.PHONE_REMOVED
            is ApiFailure.AppBug, ApiFailure.CookieRefused -> Problem.APP_FAILURE
            is ApiFailure.UnexpectedAnswer -> Problem.SERVER_DOWN
            is ApiFailure.Network -> of(failure.failure)
        }

    fun of(failure: NetworkFailure): Problem =
        when (failure) {
            NetworkFailure.NO_NETWORK -> Problem.NO_NETWORK
            NetworkFailure.UNREACHABLE -> Problem.SERVER_DOWN
            NetworkFailure.CERTIFICATE -> Problem.CERTIFICATE
        }

    fun of(problem: KeyProblem): Problem =
        when (problem) {
            KeyProblem.INVALIDATED -> Problem.KEY_INVALIDATED
            KeyProblem.CANCELLED -> Problem.CANCELLED
            KeyProblem.LOCKED_OUT -> Problem.LOCKED_OUT
            KeyProblem.NO_SCREEN_LOCK -> Problem.NO_SCREEN_LOCK
            KeyProblem.SENSOR_UNAVAILABLE -> Problem.SENSOR_UNAVAILABLE
            KeyProblem.FAILED -> Problem.APP_FAILURE
        }
}
