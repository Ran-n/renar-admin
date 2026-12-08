/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:09.451632
+ Revised: 	2026/12/08 21:38:53.193652
*/

/*
 * The sentence for each problem and update failure the model names, in the
 * phone's language (res/values and res/values-es hold every key; a test
 * keeps them equal). The model decides which applies; this only words it.
 */
package com.breren.renar.admin.ui.shared

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.breren.renar.admin.model.access.Problem
import com.breren.renar.admin.model.update.InstallReason
import com.breren.renar.admin.model.update.NetworkReason
import com.breren.renar.admin.model.update.UpdateFailure
import com.breren.renar.admin.ui.R

/** The string resource that explains [problem]. */
@StringRes
fun problemText(problem: Problem): Int =
    when (problem) {
        Problem.NO_NETWORK -> R.string.problem_no_network
        Problem.SERVER_DOWN -> R.string.problem_server_down
        Problem.CERTIFICATE -> R.string.problem_certificate
        Problem.PHONE_REMOVED -> R.string.problem_phone_removed
        Problem.KEY_INVALIDATED -> R.string.problem_key_invalidated
        Problem.PAIRING_REFUSED -> R.string.problem_pairing_refused
        Problem.NOT_AN_INVITE -> R.string.problem_not_an_invite
        Problem.NEWER_INVITE -> R.string.problem_newer_invite
        Problem.NOT_HTTPS -> R.string.problem_not_https
        Problem.NO_SCREEN_LOCK -> R.string.problem_no_screen_lock
        Problem.LOCKED_OUT -> R.string.problem_locked_out
        Problem.SENSOR_UNAVAILABLE -> R.string.problem_sensor_unavailable
        Problem.CANCELLED -> R.string.problem_cancelled
        Problem.APP_FAILURE -> R.string.problem_app_failure
    }

/** The short reason a network failure gives. */
@StringRes
fun reasonText(reason: NetworkReason): Int =
    when (reason) {
        NetworkReason.TimedOut -> R.string.reason_timed_out
        NetworkReason.NotFound -> R.string.reason_not_found
        NetworkReason.ConnectionFailed -> R.string.reason_connection_failed
        NetworkReason.TooLarge -> R.string.reason_too_large
        NetworkReason.NotHttps -> R.string.reason_not_https
        NetworkReason.SecureConnectionFailed -> R.string.reason_secure_connection_failed
        NetworkReason.CutShort -> R.string.reason_cut_short
        is NetworkReason.ServerAnswered -> R.string.reason_server_answered
    }

/** Why Android didn't install an update, as words. */
@StringRes
fun installReasonText(reason: InstallReason): Int =
    when (reason) {
        InstallReason.REFUSED -> R.string.install_refused
        InstallReason.NO_SPACE -> R.string.install_no_space
        InstallReason.CONFLICT -> R.string.install_conflict
        InstallReason.INCOMPATIBLE -> R.string.install_incompatible
        InstallReason.INVALID -> R.string.install_invalid
        InstallReason.BLOCKED -> R.string.install_blocked
        InstallReason.NOT_CONFIRMED -> R.string.install_not_confirmed
        InstallReason.FAILED -> R.string.install_failed
    }

/** The reason as text ("the server answered 503"). */
@Composable
fun reasonSentence(reason: NetworkReason): String =
    if (reason is NetworkReason.ServerAnswered) {
        stringResource(R.string.reason_server_answered, reason.status)
    } else {
        stringResource(reasonText(reason))
    }

/** Why an update of [version] failed, as one sentence. */
@Composable
fun updateFailureSentence(
    version: String,
    failure: UpdateFailure,
): String =
    when (failure) {
        UpdateFailure.ChecksumMismatch -> stringResource(R.string.update_checksum_mismatch, version)
        UpdateFailure.NotSigned -> stringResource(R.string.update_not_signed, version)
        UpdateFailure.Cancelled -> stringResource(R.string.update_cancelled, version)
        is UpdateFailure.Network ->
            stringResource(
                R.string.update_download_failed,
                version,
                reasonSentence(failure.reason),
            )
        is UpdateFailure.BadAnswer, is UpdateFailure.AllSources -> stringResource(R.string.update_bad_answer)
        is UpdateFailure.Storage -> stringResource(R.string.update_storage_failed, version)
        is UpdateFailure.Install ->
            stringResource(
                R.string.update_install_failed,
                version,
                stringResource(installReasonText(failure.reason)),
            )
    }

/** Why a check failed, as one sentence: "Couldn't check for updates: GitHub: …; GitLab: …." */
@Composable
fun checkFailureSentence(failure: UpdateFailure): String {
    val reasons =
        if (failure is UpdateFailure.AllSources) {
            failure.reasons.map { "${it.source}: ${checkReason(it.failure)}" }.joinToString("; ")
        } else {
            checkReason(failure)
        }
    return stringResource(R.string.check_failed, reasons)
}

/** One source's reason, in a few words. */
@Composable
private fun checkReason(failure: UpdateFailure): String =
    if (failure is UpdateFailure.Network) reasonSentence(failure.reason) else stringResource(R.string.reason_bad_answer)
