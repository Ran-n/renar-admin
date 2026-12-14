/*
+ Authors: 	Ran# <ran.hash@proton.me>
+ Created: 	2026/12/01 11:18:08.390492
+ Revised: 	2026/12/14 20:04:11.467548
*/

/*
 * Installs a verified update through Android's PackageInstaller: the APK is
 * written into an install session (and synced), the session committed, and
 * the system's confirmation shown when Android asks for it (it always does
 * for an app that isn't a store; the first time it also asks to allow
 * installs from renar admin). Android itself checks the APK is signed with
 * the same certificate as the installed app. On success Android replaces
 * the app and shows "Open". Verification happens before this (model's
 * Updater); nothing unverified reaches here.
 */
package com.breren.renar.admin.platform.install

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.breren.renar.admin.model.logging.Logger
import com.breren.renar.admin.model.update.AppInstaller
import com.breren.renar.admin.model.update.InstallQuits
import com.breren.renar.admin.model.update.InstallReason
import com.breren.renar.admin.model.update.PendingInstall
import com.breren.renar.admin.model.update.QuitResult
import com.breren.renar.admin.model.update.UpdateException
import com.breren.renar.admin.model.update.UpdateFailure
import com.breren.renar.admin.platform.keys.ActivityHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** [AppInstaller] using PackageInstaller sessions. */
class PackageInstallerAppInstaller(
    private val context: Context,
    private val activities: ActivityHolder,
    private val log: Logger,
) : AppInstaller {
    private val quits = InstallQuits()

    // Set and read on the main thread (the status broadcasts, quit, the commit).
    private var current: PendingInstall? = null

    override suspend fun install(apk: File) {
        // Read here, on the caller's thread: a quit from now on is this install's, whatever thread it waits on.
        val ticket = quits.begin()
        val installer = context.packageManager.packageInstaller
        val sessionId = withContext(Dispatchers.IO) { writeSession(installer, apk) }
        log.info("install_session_written", "bytes" to apk.length())
        withContext(Dispatchers.Main) {
            // A quit during the write found nothing to abandon yet: the written session is abandoned here.
            ticket.checkBeforeCommit {
                installer.abandonSession(sessionId)
                log.info("install_abandoned_at_quit", "stage" to "written")
            }
            commit(installer, sessionId, ticket)
        }
    }

    private fun writeSession(
        installer: PackageInstaller,
        apk: File,
    ): Int {
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        // A full disk fails here already, before any session exists to abandon.
        val sessionId =
            try {
                installer.createSession(params)
            } catch (error: IOException) {
                throw installFailed(error)
            }
        var written = false
        try {
            installer.openSession(sessionId).use { session -> copyInto(session, apk) }
            written = true
        } catch (error: IOException) {
            throw installFailed(error)
        } finally {
            // Any failure, the unexpected ones included, leaves no staged copy behind for Android to expire.
            if (!written) installer.abandonSession(sessionId)
        }
        return sessionId
    }

    private fun installFailed(error: IOException): UpdateException {
        log.error("install_session_failed", error)
        return UpdateException(UpdateFailure.Install(InstallStatuses.reasonOf(error)), error)
    }

    private fun copyInto(
        session: PackageInstaller.Session,
        apk: File,
    ) {
        session.openWrite(SESSION_ENTRY, 0, apk.length()).use { out ->
            apk.inputStream().use { it.copyTo(out) }
            session.fsync(out)
        }
    }

    private suspend fun commit(
        installer: PackageInstaller,
        sessionId: Int,
        ticket: InstallQuits.Ticket,
    ) = suspendCancellableCoroutine { continuation ->
        val action = "${context.packageName}.INSTALL_STATUS.$sessionId"
        lateinit var receiver: BroadcastReceiver
        val pending =
            PendingInstall(
                release = {
                    context.unregisterReceiver(receiver)
                    installer.abandonSession(sessionId)
                },
                failCancelled = { continuation.resumeWithException(UpdateException(UpdateFailure.Cancelled)) },
            )
        receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    receiverContext: Context,
                    intent: Intent,
                ) {
                    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                    if (status ==
                        PackageInstaller.STATUS_PENDING_USER_ACTION
                    ) {
                        return askToConfirm(intent, pending, ticket)
                    }
                    if (!pending.answered()) return
                    context.unregisterReceiver(this)
                    current = null
                    if (status == PackageInstaller.STATUS_SUCCESS) {
                        log.info("install_done")
                        continuation.resume(Unit)
                    } else {
                        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                        log.error("install_refused", null, "status" to status, "message" to message)
                        val failure = UpdateFailure.Install(InstallStatuses.reasonOf(status))
                        continuation.resumeWithException(UpdateException(failure))
                    }
                }
            }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        current = pending
        continuation.invokeOnCancellation { pending.cancelled() }
        val statusIntent =
            PendingIntent.getBroadcast(
                context,
                sessionId,
                Intent(action).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
        CommitCleanup.commitOrRelease(
            commit = { installer.openSession(sessionId).use { it.commit(statusIntent.intentSender) } },
            release = pending::cancelled,
            fail = { error ->
                log.error("install_commit_failed", error)
                continuation.resumeWithException(UpdateException(UpdateFailure.Install(InstallReason.FAILED), error))
            },
        )
    }

    /**
     * The app quit: an install whose confirmation hasn't shown yet is abandoned (it would pop up later,
     * out of nowhere); one whose window is up, or that the person approved, is left to Android.
     */
    override fun quit(): QuitResult {
        quits.quit()
        val pending = current ?: return QuitResult.STOPPED
        if (pending.quit()) log.info("install_abandoned_at_quit", "stage" to "committed")
        return pending.quitResult()
    }

    private fun askToConfirm(
        status: Intent,
        pending: PendingInstall,
        ticket: InstallQuits.Ticket,
    ) {
        if (!ticket.allowsConfirmation(pending)) {
            log.info("install_abandoned_at_quit", "stage" to "confirmation")
            return
        }
        pending.waitingForWindow(confirm(status, pending))
    }

    /**
     * Shows the system's "Do you want to install this update?" screen from the app's window once it is
     * in front: Android may block one started from the background, and then nothing would ever answer.
     * The result drops a confirmation still waiting (the install was cancelled or timed out).
     */
    private fun confirm(
        status: Intent,
        pending: PendingInstall,
    ): () -> Unit {
        val confirmation = IntentCompat.getParcelableExtra(status, Intent.EXTRA_INTENT, Intent::class.java)
        if (confirmation == null) {
            log.error("install_confirmation_missing", null)
            return {}
        }
        return activities.front.whenResumed { activity ->
            log.info("install_confirmation_shown")
            pending.confirmationShown()
            activity.startActivity(confirmation)
        }
    }

    private companion object {
        const val SESSION_ENTRY = "renar-admin.apk"
    }
}

/**
 * A session Android won't commit (gone, or the phone refuses) mustn't leave the status receiver and
 * the written session behind, nor the caller waiting for a broadcast that never comes.
 */
internal object CommitCleanup {
    fun commitOrRelease(
        commit: () -> Unit,
        release: () -> Unit,
        fail: (Throwable) -> Unit,
    ) {
        runCatching(commit).onFailure { error ->
            release()
            fail(error)
        }
    }
}

/** PackageInstaller's answers as the model's fixed reasons; its own message is only logged. */
object InstallStatuses {
    fun reasonOf(status: Int): InstallReason =
        when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallReason.REFUSED
            PackageInstaller.STATUS_FAILURE_STORAGE -> InstallReason.NO_SPACE
            PackageInstaller.STATUS_FAILURE_CONFLICT -> InstallReason.CONFLICT
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> InstallReason.INCOMPATIBLE
            PackageInstaller.STATUS_FAILURE_INVALID -> InstallReason.INVALID
            PackageInstaller.STATUS_FAILURE_BLOCKED -> InstallReason.BLOCKED
            else -> InstallReason.FAILED
        }

    /** A session that couldn't be written: Android says "No space left" only in the message. */
    fun reasonOf(error: IOException): InstallReason =
        if (error.message.orEmpty().contains(
                "space",
                ignoreCase = true,
            )
        ) {
            InstallReason.NO_SPACE
        } else {
            InstallReason.FAILED
        }
}
